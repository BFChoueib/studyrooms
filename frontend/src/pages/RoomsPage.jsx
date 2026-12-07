import { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import api, { apiErrorMessage } from '../api/client';

function formatDate(iso) {
  return new Date(iso).toLocaleDateString(undefined, { month: 'short', day: 'numeric' });
}

const ENDPOINTS = {
  all: '/api/rooms',
  mine: '/api/rooms/mine',
  direct: '/api/dm'
};

export default function RoomsPage() {
  const navigate = useNavigate();

  const [tab, setTab] = useState('all');
  const [rooms, setRooms] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [showForm, setShowForm] = useState(false);
  const [form, setForm] = useState({ name: '', description: '' });
  const [creating, setCreating] = useState(false);
  const [busyRoomId, setBusyRoomId] = useState(null);

  const [dmSearchOpen, setDmSearchOpen] = useState(false);
  const [userQuery, setUserQuery] = useState('');
  const [userResults, setUserResults] = useState([]);
  const [searching, setSearching] = useState(false);

  const loadRooms = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const { data } = await api.get(ENDPOINTS[tab]);
      setRooms(data);
    } catch (err) {
      setError(apiErrorMessage(err, 'Could not load rooms'));
    } finally {
      setLoading(false);
    }
  }, [tab]);

  useEffect(() => {
    loadRooms();
  }, [loadRooms]);

  // Debounced username search for starting a direct message.
  useEffect(() => {
    if (!dmSearchOpen) return undefined;

    const query = userQuery.trim();
    if (query.length < 2) {
      setUserResults([]);
      setSearching(false);
      return undefined;
    }

    let cancelled = false;
    setSearching(true);
    const timer = setTimeout(async () => {
      try {
        const { data } = await api.get('/api/users', { params: { q: query } });
        if (!cancelled) setUserResults(data);
      } catch (err) {
        if (!cancelled) setError(apiErrorMessage(err, 'Could not search users'));
      } finally {
        if (!cancelled) setSearching(false);
      }
    }, 300);

    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
  }, [userQuery, dmSearchOpen]);

  function switchTab(next) {
    setTab(next);
    setShowForm(false);
    if (next !== 'direct') setDmSearchOpen(false);
    setUserQuery('');
    setUserResults([]);
  }

  async function createRoom(event) {
    event.preventDefault();
    setError('');
    setCreating(true);
    try {
      const { data } = await api.post('/api/rooms', {
        name: form.name.trim(),
        description: form.description.trim() || null
      });
      setForm({ name: '', description: '' });
      setShowForm(false);
      navigate(`/rooms/${data.id}`);
    } catch (err) {
      setError(apiErrorMessage(err, 'Could not create the room'));
    } finally {
      setCreating(false);
    }
  }

  async function joinRoom(roomId) {
    setError('');
    setBusyRoomId(roomId);
    try {
      await api.post(`/api/rooms/${roomId}/join`);
      navigate(`/rooms/${roomId}`);
    } catch (err) {
      setError(apiErrorMessage(err, 'Could not join the room'));
    } finally {
      setBusyRoomId(null);
    }
  }

  async function leaveRoom(roomId, name) {
    if (!window.confirm(`Leave "${name}"? You can rejoin later.`)) return;
    setError('');
    setBusyRoomId(roomId);
    try {
      await api.delete(`/api/rooms/${roomId}/leave`);
      setRooms((prev) => prev.filter((room) => room.id !== roomId));
    } catch (err) {
      setError(apiErrorMessage(err, 'Could not leave the room'));
    } finally {
      setBusyRoomId(null);
    }
  }

  async function startDirectMessage(username) {
    setError('');
    setBusyRoomId(username);
    try {
      const { data } = await api.post(`/api/dm/${encodeURIComponent(username)}`);
      navigate(`/rooms/${data.id}`);
    } catch (err) {
      setError(apiErrorMessage(err, 'Could not start the conversation'));
    } finally {
      setBusyRoomId(null);
    }
  }

  return (
    <div className="rooms-page">
      <section className="rooms-hero">
        <div>
          <span className="eyebrow">Study together, live</span>
          <h1>Find your study group</h1>
          <p>Create a room for a subject, join an existing one, or message a classmate directly.</p>
        </div>
        {tab === 'direct' ? (
          <button className="btn btn-primary" onClick={() => setDmSearchOpen((value) => !value)}>
            {dmSearchOpen ? 'Close' : '+ New message'}
          </button>
        ) : (
          <button className="btn btn-primary" onClick={() => setShowForm((value) => !value)}>
            {showForm ? 'Close' : '+ New room'}
          </button>
        )}
      </section>

      {showForm && (
        <form className="card create-room" onSubmit={createRoom}>
          <h2>Create a room</h2>
          <label htmlFor="room-name">Room name</label>
          <input
            id="room-name"
            value={form.name}
            onChange={(e) => setForm({ ...form, name: e.target.value })}
            placeholder="e.g. Machine Learning"
            minLength={3}
            maxLength={100}
            required
            autoFocus
          />
          <label htmlFor="room-description">Description <span className="muted">(optional)</span></label>
          <textarea
            id="room-description"
            rows={3}
            value={form.description}
            onChange={(e) => setForm({ ...form, description: e.target.value })}
            placeholder="What will you study here?"
            maxLength={500}
          />
          <div className="row-actions">
            <button type="submit" className="btn btn-primary" disabled={creating}>
              {creating ? 'Creating…' : 'Create room'}
            </button>
            <button type="button" className="btn btn-ghost" onClick={() => setShowForm(false)}>
              Cancel
            </button>
          </div>
        </form>
      )}

      {dmSearchOpen && tab === 'direct' && (
        <div className="card dm-search">
          <h2>New direct message</h2>
          <p className="muted">Search a classmate by username to open a private conversation.</p>
          <label htmlFor="dm-search-input">Username</label>
          <input
            id="dm-search-input"
            value={userQuery}
            onChange={(e) => setUserQuery(e.target.value)}
            placeholder="Type at least 2 characters"
            autoFocus
          />

          <div className="dm-results">
            {searching && <span className="muted">Searching…</span>}
            {!searching && userQuery.trim().length >= 2 && userResults.length === 0 && (
              <span className="muted">No users found.</span>
            )}
            {userResults.map((user) => (
              <button
                key={user.id}
                type="button"
                className="dm-result"
                onClick={() => startDirectMessage(user.username)}
                disabled={busyRoomId === user.username}
              >
                <span className="online-avatar">{user.username.slice(0, 1).toUpperCase()}</span>
                <span>@{user.username}</span>
                <span className="dm-open">Message →</span>
              </button>
            ))}
          </div>
        </div>
      )}

      {error && <div className="alert alert-error" role="alert">{error}</div>}

      <div className="tabs" role="tablist" aria-label="Room lists">
        <button
          role="tab"
          aria-selected={tab === 'all'}
          className={tab === 'all' ? 'tab active' : 'tab'}
          onClick={() => switchTab('all')}
        >
          All rooms
        </button>
        <button
          role="tab"
          aria-selected={tab === 'mine'}
          className={tab === 'mine' ? 'tab active' : 'tab'}
          onClick={() => switchTab('mine')}
        >
          My rooms
        </button>
        <button
          role="tab"
          aria-selected={tab === 'direct'}
          className={tab === 'direct' ? 'tab active' : 'tab'}
          onClick={() => switchTab('direct')}
        >
          Direct messages
        </button>
        <span className="tab-count">{loading ? '…' : `${rooms.length} item${rooms.length === 1 ? '' : 's'}`}</span>
      </div>

      {loading ? (
        <div className="room-grid">
          {[1, 2, 3].map((n) => <div key={n} className="room-card skeleton" />)}
        </div>
      ) : rooms.length === 0 ? (
        <div className="empty-state">
          <h3>
            {tab === 'mine' && 'You have not joined any room yet'}
            {tab === 'direct' && 'No direct conversations yet'}
            {tab === 'all' && 'No rooms yet'}
          </h3>
          <p>
            {tab === 'mine' && 'Browse all rooms and join one, or create your own.'}
            {tab === 'direct' && 'Start a private conversation with a classmate.'}
            {tab === 'all' && 'Be the first to create a study room.'}
          </p>
          {tab === 'mine' && (
            <button className="btn btn-primary" onClick={() => switchTab('all')}>Browse all rooms</button>
          )}
          {tab === 'direct' && (
            <button className="btn btn-primary" onClick={() => setDmSearchOpen(true)}>Start a conversation</button>
          )}
        </div>
      ) : (
        <div className="room-grid">
          {rooms.map((room) => (
            <article className="room-card" key={room.id}>
              <div className="room-card-top">
                <span
                  className={
                    room.type === 'DIRECT'
                      ? 'badge badge-direct'
                      : room.joined ? 'badge badge-joined' : 'badge'
                  }
                >
                  {room.type === 'DIRECT' ? 'Direct' : room.joined ? 'Joined' : 'Open'}
                </span>
                <div className="room-card-indicators">
                  {room.unreadCount > 0 && (
                    <span className="unread-badge" title={`${room.unreadCount} unread message(s)`}>
                      {room.unreadCount > 99 ? '99+' : room.unreadCount}
                    </span>
                  )}
                  <span className="muted">
                    {room.memberCount} member{room.memberCount === 1 ? '' : 's'}
                  </span>
                </div>
              </div>

              <h3>{room.name}</h3>
              <p className="room-description">{room.description || 'No description yet.'}</p>
              <p className="room-meta">
                by {room.createdBy.username} · {formatDate(room.createdAt)}
              </p>

              <div className="room-actions">
                {room.joined ? (
                  <>
                    <button className="btn btn-primary btn-sm" onClick={() => navigate(`/rooms/${room.id}`)}>
                      Open chat
                    </button>
                    <button
                      className="btn btn-ghost btn-sm"
                      onClick={() => leaveRoom(room.id, room.name)}
                      disabled={busyRoomId === room.id}
                    >
                      Leave
                    </button>
                  </>
                ) : (
                  <button
                    className="btn btn-primary btn-sm"
                    onClick={() => joinRoom(room.id)}
                    disabled={busyRoomId === room.id}
                  >
                    {busyRoomId === room.id ? 'Joining…' : 'Join room'}
                  </button>
                )}
              </div>
            </article>
          ))}
        </div>
      )}
    </div>
  );
}
