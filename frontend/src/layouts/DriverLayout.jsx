import {
  Bell,
  Bus,
  BusFront,
  History,
  LayoutDashboard,
  LogOut,
  Map,
  Menu,
  Navigation,
  UserCircle,
  X,
} from 'lucide-react';
import { useState } from 'react';
import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import { NetworkStatusBanner } from '../components/common/NetworkStatusBanner';
import { useAuth } from '../hooks/useAuth';

const NAV_ITEMS = [
  { to: '/driver/dashboard', label: 'Dashboard', icon: LayoutDashboard },
  { to: '/driver/buses', label: 'My Buses', icon: Bus },
  { to: '/driver/routes', label: 'Routes', icon: Map },
  { to: '/driver/active-trip', label: 'Active Trip', icon: Navigation },
  { to: '/driver/pickup-requests', label: 'Pickup Requests', icon: Bell },
  { to: '/driver/history', label: 'Trip History', icon: History },
  { to: '/driver/profile', label: 'Profile', icon: UserCircle },
];

export function DriverLayout() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const [sidebarOpen, setSidebarOpen] = useState(false);

  const handleLogout = async () => {
    await logout();
    navigate('/');
  };

  return (
    <div className="min-h-screen bg-[#F5F7FA] flex">
      {/* Mobile backdrop */}
      {sidebarOpen && (
        <div
          className="fixed inset-0 z-40 bg-slate-900/50 lg:hidden"
          onClick={() => setSidebarOpen(false)}
        />
      )}

      {/* Sidebar */}
      <aside
        className={`fixed inset-y-0 left-0 z-50 w-60 bg-[#1E3048] text-white flex flex-col transition-transform lg:static lg:translate-x-0 ${
          sidebarOpen ? 'translate-x-0' : '-translate-x-full'
        }`}
      >
        <div className="h-16 px-5 flex items-center justify-between border-b border-white/10">
          <div className="flex items-center gap-2.5">
            <span className="w-8 h-8 rounded-lg bg-[#1677FF] flex items-center justify-center">
              <BusFront className="w-4 h-4 text-white" />
            </span>
            <div>
              <p className="text-sm font-semibold leading-tight">TransitTrack</p>
              <p className="text-[11px] text-slate-300">Driver Portal</p>
            </div>
          </div>
          <button
            type="button"
            onClick={() => setSidebarOpen(false)}
            className="lg:hidden p-1 text-slate-300 hover:text-white cursor-pointer"
            aria-label="Close navigation"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        <nav className="flex-1 px-3 py-4 space-y-1 overflow-y-auto">
          {NAV_ITEMS.map(({ to, label, icon: Icon }) => (
            <NavLink
              key={to}
              to={to}
              onClick={() => setSidebarOpen(false)}
              className={({ isActive }) =>
                `flex items-center gap-3 px-3 h-11 rounded-lg text-sm font-medium transition-colors ${
                  isActive
                    ? 'bg-[#1677FF] text-white'
                    : 'text-slate-200 hover:bg-white/10 hover:text-white'
                }`
              }
            >
              <Icon className="w-5 h-5 shrink-0" />
              <span>{label}</span>
            </NavLink>
          ))}
        </nav>

        <div className="p-3 border-t border-white/10 space-y-2">
          <div className="px-3 py-2 text-xs text-slate-300 truncate">
            Signed in as <span className="text-white font-semibold">{user?.fullName}</span>
          </div>
          <button
            type="button"
            onClick={handleLogout}
            className="w-full flex items-center gap-3 px-3 h-11 rounded-lg text-sm font-medium text-slate-200 hover:bg-red-600/20 hover:text-red-200 cursor-pointer"
          >
            <LogOut className="w-5 h-5" />
            <span>Logout</span>
          </button>
        </div>
      </aside>

      {/* Main Content */}
      <div className="flex-1 flex flex-col min-w-0">
        <header className="h-16 bg-white border-b border-[#E2E8F0] px-4 lg:px-6 flex items-center justify-between lg:hidden">
          <button
            type="button"
            onClick={() => setSidebarOpen(true)}
            className="p-2 rounded-lg border border-[#E2E8F0] text-[#0F172A] cursor-pointer"
            aria-label="Open navigation"
          >
            <Menu className="w-5 h-5" />
          </button>
          <span className="font-semibold text-sm text-[#0F172A]">Driver Portal</span>
          <span className="w-9" />
        </header>

        <NetworkStatusBanner />

        <main className="flex-1 p-4 md:p-6 max-w-[1440px] w-full mx-auto">
          <Outlet />
        </main>
      </div>
    </div>
  );
}
