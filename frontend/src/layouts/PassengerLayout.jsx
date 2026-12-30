import {
  Bell,
  BusFront,
  ChevronDown,
  History,
  LogIn,
  LogOut,
  Menu,
  PanelLeftClose,
  PanelLeftOpen,
  Radio,
  Search,
  UserCircle,
  UserPlus,
  X,
} from 'lucide-react';
import { useEffect, useRef, useState } from 'react';
import { Link, NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { NetworkStatusBanner } from '../components/common/NetworkStatusBanner';
import { useAuth } from '../hooks/useAuth';

const NAV_ITEMS = [
  { to: '/passenger/dashboard', label: 'Search Buses', icon: Search },
  { to: '/passenger/live-tracking', label: 'Live Tracking', icon: Radio },
  { to: '/passenger/pickup-requests', label: 'Pickup Requests', icon: Bell },
  { to: '/passenger/history', label: 'Tracking History', icon: History },
  { to: '/passenger/profile', label: 'Profile', icon: UserCircle },
];

function getInitials(name) {
  if (!name) return 'GU';
  return (
    name
      .trim()
      .split(/\s+/)
      .slice(0, 2)
      .map((p) => p[0]?.toUpperCase() || '')
      .join('') || 'GU'
  );
}

export function PassengerLayout() {
  const { user, isAuthenticated, logout } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [sidebarOpen, setSidebarOpen] = useState(false);
  const [collapsed, setCollapsed] = useState(false);
  const [menuOpen, setMenuOpen] = useState(false);
  const menuRef = useRef(null);

  const currentPathWithQuery = `${location.pathname}${location.search}`;

  useEffect(() => {
    setMenuOpen(false);
  }, [location.pathname, location.search]);

  useEffect(() => {
    const handleOutsideClick = (event) => {
      if (menuRef.current && !menuRef.current.contains(event.target)) {
        setMenuOpen(false);
      }
    };
    document.addEventListener('mousedown', handleOutsideClick);
    return () => document.removeEventListener('mousedown', handleOutsideClick);
  }, []);

  const handleLogout = async () => {
    setMenuOpen(false);
    await logout();
    navigate('/passenger/dashboard');
  };

  return (
    <div className="min-h-screen bg-[#F5F7FA] flex">
      {sidebarOpen && (
        <div
          className="fixed inset-0 z-40 bg-slate-900/50 lg:hidden"
          onClick={() => setSidebarOpen(false)}
        />
      )}

      <aside
        className={`fixed inset-y-0 left-0 z-50 bg-[#1E3048] text-white flex flex-col transition-all duration-200 lg:static lg:translate-x-0 ${
          collapsed ? 'lg:w-20 w-60' : 'w-60'
        } ${sidebarOpen ? 'translate-x-0' : '-translate-x-full'}`}
      >
        <div className="h-16 px-4 flex items-center justify-between border-b border-white/10">
          <Link to="/" className="flex items-center gap-2.5 min-w-0">
            <span className="w-8 h-8 rounded-lg bg-[#1677FF] flex items-center justify-center shrink-0">
              <BusFront className="w-4 h-4 text-white" />
            </span>
            {!collapsed && (
              <div className="truncate">
                <p className="text-sm font-semibold leading-tight">TransitTrack</p>
                <p className="text-[11px] text-slate-300">Passenger Portal</p>
              </div>
            )}
          </Link>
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
              title={collapsed ? label : undefined}
              onClick={() => setSidebarOpen(false)}
              className={({ isActive }) =>
                `flex items-center gap-3 px-3 h-11 rounded-lg text-sm font-medium transition-colors ${
                  collapsed ? 'lg:justify-center lg:px-0' : ''
                } ${
                  isActive
                    ? 'bg-[#1677FF] text-white'
                    : 'text-slate-200 hover:bg-white/10 hover:text-white'
                }`
              }
            >
              <Icon className="w-5 h-5 shrink-0" />
              {!collapsed && <span className="truncate">{label}</span>}
            </NavLink>
          ))}
        </nav>

        <div className="p-3 border-t border-white/10 space-y-2">
          <button
            type="button"
            onClick={() => setCollapsed((c) => !c)}
            className={`hidden lg:flex w-full items-center gap-3 px-3 h-10 rounded-lg text-xs font-medium text-slate-300 hover:bg-white/10 hover:text-white cursor-pointer ${
              collapsed ? 'justify-center px-0' : ''
            }`}
          >
            {collapsed ? <PanelLeftOpen className="w-4 h-4 shrink-0" /> : <PanelLeftClose className="w-4 h-4 shrink-0" />}
            {!collapsed && <span>Collapse Sidebar</span>}
          </button>

          {isAuthenticated ? (
            <>
              {!collapsed && (
                <div className="px-3 py-1.5 text-xs text-slate-300 truncate">
                  Signed in as <span className="text-white font-semibold">{user?.fullName}</span>
                </div>
              )}
              <button
                type="button"
                onClick={handleLogout}
                title={collapsed ? 'Logout' : undefined}
                className={`w-full flex items-center gap-3 px-3 h-11 rounded-lg text-sm font-medium text-slate-200 hover:bg-red-600/20 hover:text-red-200 cursor-pointer ${
                  collapsed ? 'lg:justify-center lg:px-0' : ''
                }`}
              >
                <LogOut className="w-5 h-5 shrink-0" />
                {!collapsed && <span>Logout</span>}
              </button>
            </>
          ) : (
            <Link
              to="/passenger/login"
              state={{ from: currentPathWithQuery }}
              title={collapsed ? 'Login / Sign Up' : undefined}
              className={`w-full flex items-center gap-3 px-3 h-11 rounded-lg text-sm font-medium text-amber-200 hover:bg-white/10 hover:text-white ${
                collapsed ? 'lg:justify-center lg:px-0' : ''
              }`}
            >
              <LogIn className="w-5 h-5 shrink-0" />
              {!collapsed && <span>Login / Sign Up</span>}
            </Link>
          )}
        </div>
      </aside>

      <div className="flex-1 flex flex-col min-w-0">
        <header className="h-16 bg-white border-b border-[#E2E8F0] px-4 lg:px-6 flex items-center justify-between gap-3">
          <div className="flex items-center gap-3">
            <button
              type="button"
              onClick={() => setSidebarOpen(true)}
              className="lg:hidden p-2 rounded-lg border border-[#E2E8F0] text-[#0F172A] cursor-pointer"
              aria-label="Open navigation"
            >
              <Menu className="w-5 h-5" />
            </button>
            <span className="font-semibold text-sm text-[#0F172A] lg:hidden">Passenger Portal</span>
          </div>

          <div className="flex items-center gap-2.5 ml-auto">
            <Link
              to="/passenger/live-tracking"
              className="inline-flex items-center gap-1.5 px-3.5 h-9 rounded-full bg-amber-50 hover:bg-amber-100 text-amber-700 border border-amber-200/80 text-xs font-semibold transition-colors"
            >
              <Radio className="w-3.5 h-3.5 text-amber-600" />
              <span>Live Tracking</span>
            </Link>

            <button
              type="button"
              onClick={() => navigate('/passenger/pickup-requests')}
              aria-label="Pickup Requests"
              className="w-9 h-9 rounded-full border border-[#E2E8F0] bg-white hover:bg-slate-50 text-slate-600 flex items-center justify-center cursor-pointer"
            >
              <Bell className="w-4 h-4" />
            </button>

            <div className="relative" ref={menuRef}>
              <button
                type="button"
                onClick={() => setMenuOpen((open) => !open)}
                aria-expanded={menuOpen}
                aria-haspopup="menu"
                className="flex items-center gap-2 pl-1.5 pr-2.5 h-9 rounded-full border border-[#E2E8F0] bg-white hover:bg-slate-50 cursor-pointer"
              >
                {isAuthenticated && user?.avatarUrl ? (
                  <img
                    src={user.avatarUrl}
                    alt={user.fullName || 'Passenger avatar'}
                    referrerPolicy="no-referrer"
                    className="w-7 h-7 rounded-full object-cover"
                  />
                ) : (
                  <span className="w-7 h-7 rounded-full bg-amber-500 text-white text-[11px] font-semibold flex items-center justify-center">
                    {isAuthenticated ? getInitials(user?.fullName) : 'GU'}
                  </span>
                )}
                <span className="hidden sm:inline text-xs font-semibold text-slate-700 max-w-[120px] truncate">
                  {isAuthenticated ? user?.fullName : 'Guest'}
                </span>
                <ChevronDown className="w-3.5 h-3.5 text-slate-400" />
              </button>

              {menuOpen && (
                <div
                  role="menu"
                  className="absolute right-0 mt-2 w-48 bg-white border border-[#E2E8F0] rounded-xl shadow-lg py-1.5 z-50"
                >
                  {isAuthenticated ? (
                    <>
                      <Link
                        to="/passenger/profile"
                        role="menuitem"
                        className="flex items-center gap-2 px-3.5 py-2 text-xs font-medium text-slate-700 hover:bg-slate-50"
                      >
                        <UserCircle className="w-4 h-4 text-slate-400" />
                        Profile
                      </Link>
                      <button
                        type="button"
                        role="menuitem"
                        onClick={handleLogout}
                        className="w-full flex items-center gap-2 px-3.5 py-2 text-xs font-medium text-red-600 hover:bg-red-50 text-left cursor-pointer"
                      >
                        <LogOut className="w-4 h-4" />
                        Logout
                      </button>
                    </>
                  ) : (
                    <>
                      <Link
                        to="/passenger/login"
                        state={{ from: currentPathWithQuery }}
                        role="menuitem"
                        className="flex items-center gap-2 px-3.5 py-2 text-xs font-medium text-slate-700 hover:bg-slate-50"
                      >
                        <LogIn className="w-4 h-4 text-amber-600" />
                        Login
                      </Link>
                      <Link
                        to="/passenger/signup"
                        state={{ from: currentPathWithQuery }}
                        role="menuitem"
                        className="flex items-center gap-2 px-3.5 py-2 text-xs font-medium text-slate-700 hover:bg-slate-50"
                      >
                        <UserPlus className="w-4 h-4 text-slate-500" />
                        Sign Up
                      </Link>
                    </>
                  )}
                </div>
              )}
            </div>
          </div>
        </header>

        <NetworkStatusBanner />

        <main className="flex-1 p-4 md:p-6 max-w-[1440px] w-full mx-auto">
          <Outlet />
        </main>
      </div>
    </div>
  );
}
