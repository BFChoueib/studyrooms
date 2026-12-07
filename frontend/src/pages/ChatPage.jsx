import { Client } from '@stomp/stompjs';
import SockJS from 'sockjs-client/dist/sockjs.min.js';
import { useCallback, useEffect, useRef, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import api, { WS_URL, apiErrorMessage } from '../api/client';
import { useAuth } from '../auth/AuthContext';

function mergeMessages(current, incoming) {
  const byKey = new Map();

  for (const message of current) {
    byKey.set(message.id ?? `${message.createdAt}-${message.sender?.id}-${message.content}`, message);
  }
  for (const message of incoming) {
    byKey.set(message.id ?? `${message.createdAt}-${message.sender?.id}-${message.content}`, message);
  }

  return [...byKey.values()].sort((a, b) => (a.id ?? 0) - (b.id ?? 0));
}

function Message({ message, mine }) {
  const time = new Date(message.createdAt).toLocaleTimeString([], {
    hour: '2-digit',
    minute: '2-digit'
  });

  return (
    <div className={`message ${mine ? 'message-mine' : ''}`}>
      <div className="message-meta">
        <span className="message-sender">{mine ? 'You' : message.sender.username}</span>
        <span>{time}</span>
      </div>
      <div className="message-bubble">{message.content}</div>
    </div>
  );
}

export default function ChatPage() {
  const { roomId } = useParams();
  const { token, user } = useAuth();
  const navigate = useNavigate();

  const [room, setRoom] = useState(null);
  const [messages, setMessages] = useState([]);
  const [loadingRoom, setLoadingRoom] = useState(true);
  const [loadingHistory, setLoadingHistory] = useState(false);
  const [error, setError] = useState('');
  const [socketError, setSocketError] = useState('');
  const [connected, setConnected] = useState(false);
  const [draft, setDraft] = useState('');
  const [hasMore, setHasMore] = useState(false);
  const [nextCursor, setNextCursor] = useState(null);
  const [loadingOlder, setLoadingOlder] = useState(false);
  const [showJump, setShowJump] = useState(false);
  const [joining, setJoining] = useState(false);

  const clientRef = useRef(null);
  const scrollRef = useRef(null);
  const atBottomRef = useRef(true);
  const initialScrollRef = useRef(false);

  const scrollToBottom = useCallback((smooth = false) => {
    const el = scrollRef.current;
    if (!el) return;
    el.scrollTo({ top: el.scrollHeight, behavior: smooth ? 'smooth' : 'auto' });
    atBottomRef.current = true;
    setShowJump(false);
  }, []);

  // 1) Load the room itself.
  useEffect(() => {
    let cancelled = false;
    setLoadingRoom(true);
    setError('');
    setRoom(null);
    setMessages([]);
    setHasMore(false);
    setNextCursor(null);
    setShowJump(false);
    setConnected(false);
    initialScrollRef.current = false;

    api.get(`/api/rooms/${roomId}`)
      .then(({ data }) => {
        if (!cancelled) {
          setRoom(data);
          document.title = `${data.name} · StudyRooms`;
        }
      })
      .catch((err) => {
        if (!cancelled) setError(apiErrorMessage(err, 'Could not load this room'));
      })
      .finally(() => {
        if (!cancelled) setLoadingRoom(false);
      });

    return () => { cancelled = true; };
  }, [roomId]);

  // 2) Load the latest page of history once we are a member.
  useEffect(() => {
    if (!room?.joined) return undefined;

    let cancelled = false;
    setLoadingHistory(true);

    api.get(`/api/rooms/${roomId}/messages`, { params: { size: 30 } })
      .then(({ data }) => {
        if (cancelled) return;
        setMessages((prev) => mergeMessages(prev, data.messages));
        setHasMore(data.hasMore);
        setNextCursor(data.nextCursor);
        initialScrollRef.current = true;
      })
      .catch((err) => {
        if (!cancelled) setError(apiErrorMessage(err, 'Could not load message history'));
      })
      .finally(() => {
        if (!cancelled) setLoadingHistory(false);
      });

    return () => { cancelled = true; };
  }, [room?.joined, roomId]);

  // 3) Scroll to the newest message after the first history load.
  useEffect(() => {
    if (!initialScrollRef.current) return;
    initialScrollRef.current = false;
    requestAnimationFrame(() => scrollToBottom(false));
  }, [messages, scrollToBottom]);

  // 4) Connect STOMP/SockJS while this room is open.
  useEffect(() => {
    if (!room?.joined || !token) return undefined;

    let disposed = false;
    const base = WS_URL.replace(/\/$/, '');

    const client = new Client({
      // SockJS falls back to HTTP streaming/polling if raw WebSockets are blocked.
      webSocketFactory: () => new SockJS(`${base}/ws`),
      // The JWT is checked by the server on the STOMP CONNECT frame.
      connectHeaders: { Authorization: `Bearer ${token}` },
      reconnectDelay: 5000,
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,
      onConnect: () => {
        if (disposed) { client.deactivate(); return; }
        setConnected(true);
        setSocketError('');

        client.subscribe(`/topic/rooms/${roomId}`, (frame) => {
          const incoming = JSON.parse(frame.body);
          const mine = incoming.sender?.username === user?.username;

          setMessages((prev) => mergeMessages(prev, [incoming]));

          if (mine || atBottomRef.current) {
            requestAnimationFrame(() => scrollToBottom(true));
          } else {
            setShowJump(true);
          }
        });
      },
      onStompError: (frame) => {
        setConnected(false);
        setSocketError(frame.headers.message || frame.body || 'WebSocket error');
      },
      onWebSocketClose: () => {
        if (!disposed) setConnected(false);
      }
    });

    clientRef.current = client;
    client.activate();

    return () => {
      disposed = true;
      clientRef.current = null;
      client.deactivate();
    };
  }, [room?.joined, roomId, token, user?.username, scrollToBottom]);

  // 5) Cleanup the page title when leaving.
  useEffect(() => () => { document.title = 'StudyRooms'; }, []);

  function handleScroll() {
    const el = scrollRef.current;
    if (!el) return;
    const atBottom = el.scrollHeight - el.scrollTop - el.clientHeight < 80;
    atBottomRef.current = atBottom;
    if (atBottom) setShowJump(false);
  }

  async function loadOlder() {
    if (!hasMore || !nextCursor || loadingOlder) return;
    const el = scrollRef.current;
    const previousHeight = el?.scrollHeight ?? 0;
    const previousTop = el?.scrollTop ?? 0;

    setLoadingOlder(true);
    setError('');
    try {
      const { data } = await api.get(`/api/rooms/${roomId}/messages`, {
        params: { size: 30, before: nextCursor }
      });
      setMessages((prev) => mergeMessages(prev, data.messages));
      setHasMore(data.hasMore);
      setNextCursor(data.nextCursor);

      // Keep the reader's position stable while older messages are prepended.
      requestAnimationFrame(() => {
        if (el) el.scrollTop = previousTop + (el.scrollHeight - previousHeight);
      });
    } catch (err) {
      setError(apiErrorMessage(err, 'Could not load older messages'));
    } finally {
      setLoadingOlder(false);
    }
  }

  function sendMessage(event) {
    event.preventDefault();
    const text = draft.trim();
    if (!text || !connected || !clientRef.current) return;

    clientRef.current.publish({
      destination: `/app/rooms/${roomId}/send`,
      body: JSON.stringify({ content: text })
    });
    setDraft('');
  }

  async function joinRoom() {
    setJoining(true);
    setError('');
    try {
      const { data } = await api.post(`/api/rooms/${roomId}/join`);
      setRoom(data);
    } catch (err) {
      setError(apiErrorMessage(err, 'Could not join the room'));
    } finally {
      setJoining(false);
    }
  }

  async function leaveRoom() {
    if (!window.confirm('Leave this room? You can rejoin later.')) return;
    try {
      await api.delete(`/api/rooms/${roomId}/leave`);
      navigate('/', { replace: true });
    } catch (err) {
      setError(apiErrorMessage(err, 'Could not leave the room'));
    }
  }

  if (loadingRoom) {
    return (
      <div className="page-center">
        <div className="spinner" aria-label="Loading room" />
      </div>
    );
  }

  if (!room) {
    return (
      <div className="empty-state">
        <h3>Room not found</h3>
        <p>{error || 'This room may have been deleted.'}</p>
        <Link className="btn btn-primary" to="/">Back to rooms</Link>
      </div>
    );
  }

  return (
    <div className="chat-page">
      <header className="chat-header">
        <div className="chat-title">
          <Link to="/" className="back-link">← All rooms</Link>
          <h1>{room.name}</h1>
          <p>
            {room.description || 'No description'} · {room.memberCount} member{room.memberCount === 1 ? '' : 's'}
          </p>
        </div>

        <div className="chat-header-actions">
          {room.joined && (
            <span className={`connection ${connected ? 'connection-on' : ''}`}>
              <span className="dot" />
              {connected ? 'Live' : 'Connecting…'}
            </span>
          )}
          {room.joined && (
            <button className="btn btn-ghost btn-sm" onClick={leaveRoom}>Leave room</button>
          )}
        </div>
      </header>

      {error && <div className="alert alert-error" role="alert">{error}</div>}
      {socketError && (
        <div className="alert alert-warning" role="alert">
          Connection problem: {socketError}. Reconnecting automatically…
        </div>
      )}

      {!room.joined ? (
        <div className="join-panel">
          <h2>You are not a member of this room</h2>
          <p>Join to read the conversation and send messages.</p>
          <button className="btn btn-primary" onClick={joinRoom} disabled={joining}>
            {joining ? 'Joining…' : 'Join room'}
          </button>
        </div>
      ) : (
        <>
          <div className="messages" ref={scrollRef} onScroll={handleScroll}>
            {hasMore && (
              <button className="load-older" onClick={loadOlder} disabled={loadingOlder}>
                {loadingOlder ? 'Loading…' : 'Load older messages'}
              </button>
            )}

            {loadingHistory ? (
              <div className="chat-note">Loading history…</div>
            ) : messages.length === 0 ? (
              <div className="chat-note">No messages yet. Say hello 👋</div>
            ) : (
              messages.map((message) => (
                <Message
                  key={message.id ?? `${message.createdAt}-${message.sender?.id}-${message.content}`}
                  message={message}
                  mine={message.sender.username === user.username}
                />
              ))
            )}
          </div>

          {showJump && (
            <button className="jump-button" onClick={() => scrollToBottom(true)}>
              ↓ New messages
            </button>
          )}

          <form className="composer" onSubmit={sendMessage}>
            <input
              value={draft}
              onChange={(e) => setDraft(e.target.value)}
              placeholder={connected ? `Message #${room.name}` : 'Connecting to chat…'}
              maxLength={4000}
              disabled={!connected}
              aria-label="Message"
            />
            <button type="submit" className="btn btn-primary" disabled={!connected || !draft.trim()}>
              Send
            </button>
          </form>
        </>
      )}
    </div>
  );
}
