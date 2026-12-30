import {
  Bell,
  ChevronDown,
  ChevronsLeft,
  ChevronsRight,
  History,
  LogIn,
  LogOut,
  Menu,
  Radio,
  Search,
  UserCircle,
  UserPlus,
  X,
} from 'lucide-react';
import { useEffect, useRef, useState } from 'react';
import { Link, NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { BrandLogo } from '../components/common/BrandLogo';
import { NetworkStatusBanner } from '../components/common/NetworkStatusBanner';
import { useAuth } from '../hooks/useAuth';

const NAV_ITEMS = [
  { to: '/passenger/dashboard', label: 'Search Buses', icon: Search },
  { to: '/passenger/live-tracking', label: 'Live Tracking', icon: Radio },
  { to: '/passenger/pickup-requests', label: 'Pickup Requests', icon: Bell },
  { to: '/passenger/history', label: 'Tracking History', icon: History },
  { to: '/passenger/profile', label: 'Profile', icon: UserCircle },
];

const EXTRA_TITLES = {
  '/passenger/available-buses': 'Available Buses',
  '/passenger/trip-progress': 'Route Progress',
};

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
  const currentTitle =
    EXTRA_TITLES[location.pathname] ||
    NAV_ITEMS.find((item) => location.pathname.startsWith(item.to))?.label ||
    'Passenger Portal';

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
    <div className="min-h-screen bg-[#F8F9FB] flex flex-col">
      {/* Top Full-Width Header */}
      <header className="h-16 bg-white border-b border-[#ECEEF2] px-4 lg:px-6 flex items-center justify-between gap-3 sticky top-0 z-40">
        <div className="flex items-center gap-3 min-w-0">
          <button
            type="button"
            onClick={() => setSidebarOpen(true)}
            className="lg:hidden p-2 rounded-lg border border-[#E2E8F0] text-[#111827] cursor-pointer"
            aria-label="Open navigation"
          >
            <Menu className="w-5 h-5" />
          </button>

          <Link to="/" className="flex items-center gap-2.5 shrink-0">
            <BrandLogo className="w-9 h-9" />
            <span className="text-base font-bold tracking-tight text-[#111827]">YATRIO</span>
          </Link>

          <span className="hidden sm:block h-5 w-px bg-[#E2E8F0]" aria-hidden="true" />
          <span className="hidden sm:block text-base font-medium text-[#111827] truncate">
            {currentTitle}
          </span>
        </div>

        <div className="flex items-center gap-2.5">
          <Link
            to="/passenger/live-tracking"
            className="inline-flex items-center gap-1.5 px-3.5 h-9 rounded-full bg-amber-50 hover:bg-amber-100 text-[#D97706] border border-amber-200/80 text-xs font-semibold transition-colors"
          >
            <Radio className="w-3.5 h-3.5" />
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
                <span className="w-7 h-7 rounded-full bg-[#F5A623] text-white text-[11px] font-semibold flex items-center justify-center">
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
                      <LogIn className="w-4 h-4 text-[#D97706]" />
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

      <div className="flex-1 flex min-h-0 relative">
        {sidebarOpen && (
          <div
            className="fixed inset-0 z-40 bg-slate-900/50 lg:hidden"
            onClick={() => setSidebarOpen(false)}
          />
        )}

        <aside
          className={`fixed inset-y-0 left-0 z-50 bg-white border-r border-[#ECEEF2] flex flex-col transition-all duration-200 lg:static lg:translate-x-0 ${collapsed ? 'lg:w-20 w-60' : 'w-60'
            } ${sidebarOpen ? 'translate-x-0' : '-translate-x-full'}`}
        >
          {/* Mobile drawer header */}
          <div className="h-16 px-4 flex items-center justify-between border-b border-[#ECEEF2] lg:hidden">
            <div className="flex items-center gap-2">
              <BrandLogo className="w-8 h-8" />
              <span className="font-bold text-sm text-[#111827]">YATRIO</span>
            </div>
            <button
              type="button"
              onClick={() => setSidebarOpen(false)}
              className="p-1 text-slate-500 hover:text-[#111827] cursor-pointer"
              aria-label="Close navigation"
            >
              <X className="w-5 h-5" />
            </button>
          </div>

          <nav className="flex-1 px-3 py-5 space-y-1.5 overflow-y-auto">
            {NAV_ITEMS.map(({ to, label, icon: Icon }) => (
              <NavLink
                key={to}
                to={to}
                title={collapsed ? label : undefined}
                onClick={() => setSidebarOpen(false)}
                className={({ isActive }) =>
                  `flex items-center gap-3 h-11 rounded-xl text-sm transition-colors ${collapsed ? 'lg:justify-center lg:px-0 px-3.5' : 'px-3.5'
                  } ${isActive
                    ? 'bg-[#FFF4DF] text-[#D97706] font-semibold'
                    : 'text-[#475569] font-medium hover:bg-slate-50 hover:text-[#111827]'
                  }`
                }
              >
                <Icon className="w-5 h-5 shrink-0" />
                <span className={collapsed ? 'lg:hidden' : ''}>{label}</span>
              </NavLink>
            ))}
          </nav>

          <div className="p-3 border-t border-[#ECEEF2] hidden lg:block">
            <button
              type="button"
              onClick={() => setCollapsed((c) => !c)}
              aria-label={collapsed ? 'Expand Sidebar' : 'Collapse Sidebar'}
              className={`w-full h-10 rounded-xl border border-[#F5A623] bg-white hover:bg-amber-50/60 text-xs font-medium text-[#334155] flex items-center justify-center gap-2 transition-colors cursor-pointer ${collapsed ? 'px-0' : 'px-3'
                }`}
            >
              {collapsed ? (
                <ChevronsRight className="w-4 h-4 text-[#334155]" />
              ) : (
                <>
                  <ChevronsLeft className="w-4 h-4 text-[#334155]" />
                  <span>Collapse Sidebar</span>
                </>
              )}
            </button>
          </div>
        </aside>

        <div className="flex-1 flex flex-col min-w-0">
          <NetworkStatusBanner />

          <main className="flex-1 p-4 md:p-6 max-w-[1440px] w-full mx-auto">
            <Outlet />
          </main>
        </div>
      </div>
    </div>
  );
}
