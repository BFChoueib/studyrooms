import { Link } from 'react-router-dom';
import ThemeToggle from './ThemeToggle';

/** Shared shell for the login and register pages. */
export default function AuthShell({ title, subtitle, children, footer }) {
  return (
    <div className="auth-page">
      <div className="auth-card">
        <div className="auth-top">
          <Link to="/" className="brand auth-brand">
            <span className="brand-mark">SR</span>
            <span>StudyRooms</span>
          </Link>
          <ThemeToggle />
        </div>

        <h1>{title}</h1>
        <p className="auth-subtitle">{subtitle}</p>

        {children}

        <div className="auth-footer">{footer}</div>
      </div>
      <p className="auth-caption">Real-time study rooms for students</p>
    </div>
  );
}
