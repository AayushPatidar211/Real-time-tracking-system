import { Navigate, Outlet, useLocation } from 'react-router-dom';
import { useAuth } from '../hooks/useAuth';

export function ProtectedRoute({ allowedRole, allowGuest = false }) {
  const { user, loading, isAuthenticated } = useAuth();
  const location = useLocation();

  if (loading) {
    return (
      <div className="min-h-screen flex items-center justify-center bg-[#F8F9FB]">
        <div className="bg-white border border-[#E2E8F0] rounded-xl px-6 py-4 text-sm text-[#64748B]">
          Verifying session...
        </div>
      </div>
    );
  }

  if (!isAuthenticated) {
    if (allowGuest) {
      return <Outlet />;
    }
    const loginPath = allowedRole === 'DRIVER' ? '/driver/login' : '/passenger/login';
    return <Navigate to={loginPath} state={{ from: location }} replace />;
  }

  if (allowedRole && user.role !== allowedRole) {
    const target = user.role === 'DRIVER' ? '/driver/dashboard' : '/passenger/dashboard';
    return <Navigate to={target} replace />;
  }

  return <Outlet />;
}
