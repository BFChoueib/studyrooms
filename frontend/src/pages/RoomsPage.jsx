import { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import api, { apiErrorMessage } from '../api/client';

function formatDate(iso) {
  return new Date(iso).toLocaleDateString(undefined, { month: 'short', day: 'numeric' });
}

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

  const loadRooms = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const { data } = await api.get(tab === 'mine' ? '/api/rooms/mine' : '/api/rooms');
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

  return (
    <div className="rooms-page">
      <section className="rooms-hero">
        <div>
          <span className="eyebrow">Study together, live</span>
          <h1>Find your study group</h1>
          <p>Create a room for a subject or join an existing one and start chatting.</p>
        </div>
        <button className="btn btn-primary" onClick={() => setShowForm((value) => !value)}>
          {showForm ? 'Close' : '+ New room'}
        </button>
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

      {error && <div className="alert alert-error" role="alert">{error}</div>}

      <div className="tabs" role="tablist" aria-label="Room lists">
        <button
          role="tab"
          aria-selected={tab === 'all'}
          className={tab === 'all' ? 'tab active' : 'tab'}
          onClick={() => setTab('all')}
        >
          All rooms
        </button>
        <button
          role="tab"
          aria-selected={tab === 'mine'}
          className={tab === 'mine' ? 'tab active' : 'tab'}
          onClick={() => setTab('mine')}
        >
          My rooms
        </button>
        <span className="tab-count">{loading ? '…' : `${rooms.length} room${rooms.length === 1 ? '' : 's'}`}</span>
      </div>

      {loading ? (
        <div className="room-grid">
          {[1, 2, 3].map((n) => <div key={n} className="room-card skeleton" />)}
        </div>
      ) : rooms.length === 0 ? (
        <div className="empty-state">
          <h3>{tab === 'mine' ? 'You have not joined any room yet' : 'No rooms yet'}</h3>
          <p>
            {tab === 'mine'
              ? 'Browse all rooms and join one, or create your own.'
              : 'Be the first to create a study room.'}
          </p>
          {tab === 'mine' && (
            <button className="btn btn-primary" onClick={() => setTab('all')}>Browse all rooms</button>
          )}
        </div>
      ) : (
        <div className="room-grid">
          {rooms.map((room) => (
            <article className="room-card" key={room.id}>
              <div className="room-card-top">
                <span className={room.joined ? 'badge badge-joined' : 'badge'}>
                  {room.joined ? 'Joined' : 'Open'}
                </span>
                <span className="muted">
                  {room.memberCount} member{room.memberCount === 1 ? '' : 's'}
                </span>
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
