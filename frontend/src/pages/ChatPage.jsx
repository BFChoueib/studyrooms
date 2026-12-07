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

function formatBytes(bytes) {
  if (!bytes) return '0 B';
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}

function typingLabel(names) {
  if (names.length === 0) return '';
  if (names.length === 1) return `${names[0]} is typing…`;
  if (names.length === 2) return `${names[0]} and ${names[1]} are typing…`;
  return `${names.length} people are typing…`;
}

function Message({ message, mine, onDownload, downloading }) {
  const time = new Date(message.createdAt).toLocaleTimeString([], {
    hour: '2-digit',
    minute: '2-digit'
  });

  const isFile = message.type === 'FILE' && message.file;
  const extension = isFile
    ? (message.file.name.split('.').pop() || 'file').slice(0, 4).toUpperCase()
    : '';

  return (
    <div className={`message ${mine ? 'message-mine' : ''}`}>
      <div className="message-meta">
        <span className="message-sender">{mine ? 'You' : message.sender.username}</span>
        <span>{time}</span>
      </div>

      {isFile ? (
        <>
          <div className="file-card">
            <div className="file-icon" aria-hidden="true">{extension}</div>
            <div className="file-details">
              <span className="file-name" title={message.file.name}>{message.file.name}</span>
              <span className="file-size">
                {formatBytes(message.file.size)} · {message.file.contentType}
              </span>
            </div>
            <button
              type="button"
              className="btn btn-sm file-download"
              onClick={() => onDownload(message)}
              disabled={downloading}
            >
              {downloading ? '…' : 'Download'}
            </button>
          </div>
          {message.content && <div className="file-caption">{message.content}</div>}
        </>
      ) : (
        <div className="message-bubble">{message.content}</div>
      )}
    </div>
  );
}

export default function ChatPage() {
  const { roomId } = useParams();
  const { token, user } = useAuth();
  const navigate = useNavigate();

  const [room, setRoom] = useState(null);
  const [messages, setMessages] = useState([]);
  const [onlineUsers, setOnlineUsers] = useState([]);
  const [typingUsers, setTypingUsers] = useState({});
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
  const [uploading, setUploading] = useState(false);
  const [downloadingId, setDownloadingId] = useState(null);

  const clientRef = useRef(null);
  const scrollRef = useRef(null);
  const fileInputRef = useRef(null);
  const typingTimeoutRef = useRef(null);
  const readTimerRef = useRef(null);
  const lastTypingSentRef = useRef(0);
  const atBottomRef = useRef(true);
  const initialScrollRef = useRef(false);

  const scheduleRead = useCallback(() => {
    clearTimeout(readTimerRef.current);
    readTimerRef.current = setTimeout(() => {
      api.post(`/api/rooms/${roomId}/read`).catch(() => {
        // A failed read receipt must never interrupt the chat.
      });
    }, 700);
  }, [roomId]);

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
    setOnlineUsers([]);
    setTypingUsers({});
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
        scheduleRead();
      })
      .catch((err) => {
        if (!cancelled) setError(apiErrorMessage(err, 'Could not load message history'));
      })
      .finally(() => {
        if (!cancelled) setLoadingHistory(false);
      });

    return () => { cancelled = true; };
  }, [room?.joined, roomId, scheduleRead]);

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
    const chatTopic = `/topic/rooms/${roomId}`;
    const presenceTopic = `${chatTopic}/presence`;
    const typingTopic = `${chatTopic}/typing`;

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

        // Who is online. The server re-broadcasts on every join/leave.
        client.subscribe(presenceTopic, (frame) => {
          setOnlineUsers(JSON.parse(frame.body));
        });

        // "X is typing…" events. Ephemeral, nothing saved.
        client.subscribe(typingTopic, (frame) => {
          const event = JSON.parse(frame.body);
          if (event.userId === user?.id) return;

          setTypingUsers((prev) => {
            const next = { ...prev };
            if (event.typing) next[event.username] = Date.now();
            else delete next[event.username];
            return next;
          });
        });

        // The main room stream: text and file messages.
        client.subscribe(chatTopic, (frame) => {
          const incoming = JSON.parse(frame.body);
          const mine = incoming.sender?.username === user?.username;

          setMessages((prev) => mergeMessages(prev, [incoming]));

          if (document.visibilityState === 'visible') scheduleRead();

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
        if (!disposed) {
          setConnected(false);
          setOnlineUsers([]);
        }
      }
    });

    clientRef.current = client;
    client.activate();

    return () => {
      disposed = true;
      clearTimeout(typingTimeoutRef.current);
      clearTimeout(readTimerRef.current);
      clientRef.current = null;
      client.deactivate();
    };
  }, [room?.joined, roomId, token, user?.id, user?.username, scrollToBottom, scheduleRead]);

  // 5) Expire stale typing flags if a "typing: false" event never arrives.
  useEffect(() => {
    const interval = setInterval(() => {
      setTypingUsers((prev) => {
        const now = Date.now();
        const next = {};
        let changed = false;

        for (const [name, timestamp] of Object.entries(prev)) {
          if (now - timestamp < 4500) next[name] = timestamp;
          else changed = true;
        }

        return changed ? next : prev;
      });
    }, 1000);

    return () => clearInterval(interval);
  }, []);

  // 6) Cleanup the page title when leaving.
  useEffect(() => () => { document.title = 'StudyRooms'; }, []);

  function handleScroll() {
    const el = scrollRef.current;
    if (!el) return;
    const atBottom = el.scrollHeight - el.scrollTop - el.clientHeight < 80;
    atBottomRef.current = atBottom;
    if (atBottom) setShowJump(false);
  }

  function notifyTyping() {
    if (!connected || !clientRef.current) return;

    const now = Date.now();
    if (now - lastTypingSentRef.current > 1500) {
      lastTypingSentRef.current = now;
      clientRef.current.publish({
        destination: `/app/rooms/${roomId}/typing`,
        body: JSON.stringify({ typing: true })
      });
    }

    clearTimeout(typingTimeoutRef.current);
    typingTimeoutRef.current = setTimeout(() => {
      if (clientRef.current?.connected) {
        clientRef.current.publish({
          destination: `/app/rooms/${roomId}/typing`,
          body: JSON.stringify({ typing: false })
        });
      }
    }, 2500);
  }

  function stopTyping() {
    clearTimeout(typingTimeoutRef.current);
    lastTypingSentRef.current = 0;
    if (clientRef.current?.connected) {
      clientRef.current.publish({
        destination: `/app/rooms/${roomId}/typing`,
        body: JSON.stringify({ typing: false })
      });
    }
  }

  function handleDraftChange(event) {
    setDraft(event.target.value);
    notifyTyping();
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
    stopTyping();
    setDraft('');
  }

  async function handleFileSelected(event) {
    const file = event.target.files?.[0];
    event.target.value = '';   // allow selecting the same file again later
    if (!file) return;

    const allowed = ['application/pdf', 'image/png', 'image/jpeg'];
    if (!allowed.includes(file.type)) {
      setError('Only PDF, PNG and JPG files are allowed.');
      return;
    }
    if (file.size > 5 * 1024 * 1024) {
      setError('File must be 5 MB or smaller.');
      return;
    }

    setUploading(true);
    setError('');
    try {
      const formData = new FormData();
      formData.append('file', file);
      await api.post(`/api/rooms/${roomId}/files`, formData, {
        headers: { 'Content-Type': 'multipart/form-data' }
      });
    } catch (err) {
      setError(apiErrorMessage(err, 'Could not upload the file'));
    } finally {
      setUploading(false);
    }
  }

  async function downloadFile(message) {
    setDownloadingId(message.id);
    setError('');
    try {
      const response = await api.get(message.file.downloadUrl, { responseType: 'blob' });
      const url = URL.createObjectURL(response.data);
      const link = document.createElement('a');
      link.href = url;
      link.download = message.file.name;
      document.body.appendChild(link);
      link.click();
      link.remove();
      URL.revokeObjectURL(url);
    } catch (err) {
      setError(apiErrorMessage(err, 'Could not download the file'));
    } finally {
      setDownloadingId(null);
    }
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

  const typingNames = Object.keys(typingUsers).filter((name) => name !== user.username);
  const statusText = uploading ? 'Uploading file…' : typingLabel(typingNames);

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
              {connected ? `Live · ${onlineUsers.length} online` : 'Connecting…'}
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
        <div className="chat-body">
          <div className="chat-main">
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
                    onDownload={downloadFile}
                    downloading={downloadingId === message.id}
                  />
                ))
              )}
            </div>

            {showJump && (
              <button className="jump-button" onClick={() => scrollToBottom(true)}>
                ↓ New messages
              </button>
            )}

            <div className="chat-status" aria-live="polite">{statusText || '\u00A0'}</div>

            <form className="composer" onSubmit={sendMessage}>
              <input
                ref={fileInputRef}
                type="file"
                accept=".pdf,.png,.jpg,.jpeg,application/pdf,image/png,image/jpeg"
                hidden
                onChange={handleFileSelected}
              />
              <button
                type="button"
                className="attach-button"
                title="Share a PDF, PNG or JPG (max 5 MB)"
                aria-label="Attach a file"
                onClick={() => fileInputRef.current?.click()}
                disabled={!connected || uploading}
              >
                <svg viewBox="0 0 24 24" width="18" height="18" fill="none"
                     stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
                  <path d="M21.44 11.05 12.25 20.24a6 6 0 0 1-8.49-8.49l9.19-9.19a4 4 0 0 1 5.66 5.66l-9.2 9.19a2 2 0 0 1-2.83-2.83l8.49-8.48" />
                </svg>
              </button>
              <input
                value={draft}
                onChange={handleDraftChange}
                placeholder={connected ? `Message #${room.name}` : 'Connecting to chat…'}
                maxLength={4000}
                disabled={!connected}
                aria-label="Message"
              />
              <button type="submit" className="btn btn-primary" disabled={!connected || !draft.trim()}>
                Send
              </button>
            </form>
          </div>

          <aside className="online-panel" aria-label="Online users">
            <div className="online-head">
              <h2>Online</h2>
              <span className="online-count">{onlineUsers.length}</span>
            </div>

            {onlineUsers.length === 0 ? (
              <p className="online-empty">{connected ? 'No one online.' : 'Connecting…'}</p>
            ) : (
              <ul className="online-list">
                {onlineUsers.map((onlineUser) => (
                  <li key={onlineUser.id}>
                    <span className="online-avatar" aria-hidden="true">
                      {onlineUser.username.slice(0, 1).toUpperCase()}
                    </span>
                    <span className="online-name">
                      {onlineUser.username}
                      {onlineUser.id === user.id && <span className="you-tag">you</span>}
                    </span>
                    <span className="online-dot" aria-hidden="true" />
                  </li>
                ))}
              </ul>
            )}

            <p className="online-note">Updates live as people connect and disconnect.</p>
          </aside>
        </div>
      )}
    </div>
  );
}
