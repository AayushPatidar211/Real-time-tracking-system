import { BusFront, Clock, MapPin, Navigation, Route, ShieldCheck, UserRound } from 'lucide-react';
import { Link } from 'react-router-dom';
import { useAuth } from '../hooks/useAuth';

export function LandingPage() {
  const { user, isAuthenticated } = useAuth();

  const features = [
    {
      icon: Navigation,
      title: 'Live Driver GPS Sharing',
      desc: 'Public & private bus drivers stream real-time coordinates over authenticated STOMP WebSocket channels.',
    },
    {
      icon: Route,
      title: 'Intermediate Route Matching',
      desc: 'Find buses passing through towns, fixed bus stops, and approved roadside pickup points along actual roads.',
    },
    {
      icon: Clock,
      title: 'Road-Based Arrival Estimates',
      desc: 'ETA is computed from remaining road segment distance, stop delays, and live telemetry freshness.',
    },
    {
      icon: ShieldCheck,
      title: 'Direction & Freshness Guards',
      desc: 'Rejects buses travelling away or past your pickup, and warns clearly if GPS updates become stale.',
    },
  ];

  return (
    <div className="min-h-screen bg-white text-[#0F172A] flex flex-col">
      {/* Header */}
      <header className="border-b border-[#E2E8F0] bg-white sticky top-0 z-30">
        <div className="max-w-6xl mx-auto px-4 sm:px-6 h-16 flex items-center justify-between">
          <Link to="/" className="flex items-center gap-2.5 font-semibold text-[#0F172A]">
            <span className="w-9 h-9 rounded-lg bg-[#1677FF] text-white flex items-center justify-center">
              <BusFront className="w-5 h-5" />
            </span>
            <span className="text-base sm:text-lg">TransitTrack</span>
          </Link>

          <nav className="flex items-center gap-2 sm:gap-3">
            {isAuthenticated ? (
              <Link
                to={user.role === 'DRIVER' ? '/driver/dashboard' : '/passenger/dashboard'}
                className="px-4 h-10 rounded-lg bg-[#1677FF] hover:bg-[#0958D9] text-white text-sm font-semibold inline-flex items-center"
              >
                Open Dashboard
              </Link>
            ) : (
              <>
                <Link
                  to="/passenger/login"
                  className="px-3.5 h-10 rounded-lg border border-[#CBD5E1] text-sm font-semibold text-[#0F172A] hover:bg-slate-50 inline-flex items-center"
                >
                  Passenger Login
                </Link>
                <Link
                  to="/driver/login"
                  className="px-3.5 h-10 rounded-lg bg-[#1677FF] hover:bg-[#0958D9] text-white text-sm font-semibold inline-flex items-center"
                >
                  Driver Login
                </Link>
              </>
            )}
          </nav>
        </div>
      </header>

      {/* Hero */}
      <section className="bg-[#F5F7FA] border-b border-[#E2E8F0]">
        <div className="max-w-6xl mx-auto px-4 sm:px-6 py-14 sm:py-20 text-center space-y-6">
          <div className="inline-flex items-center gap-2 px-3.5 py-1.5 rounded-full bg-[#EAF2FF] text-[#1677FF] text-xs font-semibold">
            <MapPin className="w-3.5 h-3.5" />
            Real-Time Public Transport Tracking System
          </div>

          <h1 className="text-3xl sm:text-5xl font-semibold text-[#0F172A] tracking-tight max-w-3xl mx-auto leading-tight">
            Track Local &amp; Intercity Public Buses Live Along Your Exact Route
          </h1>

          <p className="text-base sm:text-lg text-[#64748B] max-w-2xl mx-auto">
            Built for local buses, private operators, and intercity public transport. Drivers share live GPS
            progress on confirmed road routes while passengers discover approaching buses at intermediate towns,
            fixed stops, and eligible roadside pickup points.
          </p>

          <div className="flex flex-col sm:flex-row items-center justify-center gap-3 pt-2">
            <Link
              to="/passenger/login"
              className="w-full sm:w-auto px-6 h-12 rounded-lg bg-[#1677FF] hover:bg-[#0958D9] text-white text-sm font-semibold inline-flex items-center justify-center gap-2"
            >
              <UserRound className="w-5 h-5" />
              Continue as Passenger
            </Link>
            <Link
              to="/driver/login"
              className="w-full sm:w-auto px-6 h-12 rounded-lg bg-white border border-[#1677FF] text-[#1677FF] hover:bg-[#EAF2FF] text-sm font-semibold inline-flex items-center justify-center gap-2"
            >
              <BusFront className="w-5 h-5" />
              Continue as Driver
            </Link>
          </div>

          {!isAuthenticated && (
            <p className="text-xs text-[#64748B]">
              New here?{' '}
              <Link to="/passenger/signup" className="text-[#1677FF] font-medium hover:underline">
                Sign up as Passenger
              </Link>{' '}
              or{' '}
              <Link to="/driver/signup" className="text-[#1677FF] font-medium hover:underline">
                Register as Driver
              </Link>
            </p>
          )}
        </div>
      </section>

      {/* How it works */}
      <section className="max-w-6xl mx-auto px-4 sm:px-6 py-14 flex-1">
        <div className="text-center max-w-2xl mx-auto mb-10">
          <h2 className="text-2xl font-semibold text-[#0F172A]">How Real-Time Bus Tracking Works</h2>
          <p className="text-sm text-[#64748B] mt-2">
            Accurate road-matched routing with PostGIS geospatial filtering and live STOMP telemetry.
          </p>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-5">
          {features.map(({ icon: Icon, title, desc }) => (
            <div key={title} className="bg-white border border-[#E2E8F0] rounded-xl p-5 space-y-3">
              <div className="w-10 h-10 rounded-lg bg-[#EAF2FF] text-[#1677FF] flex items-center justify-center">
                <Icon className="w-5 h-5" />
              </div>
              <h3 className="text-base font-semibold text-[#0F172A]">{title}</h3>
              <p className="text-sm text-[#64748B] leading-relaxed">{desc}</p>
            </div>
          ))}
        </div>
      </section>

      {/* Footer */}
      <footer className="border-t border-[#E2E8F0] bg-[#F5F7FA]">
        <div className="max-w-6xl mx-auto px-4 sm:px-6 py-6 flex flex-col sm:flex-row items-center justify-between gap-3 text-xs text-[#64748B]">
          <span>Real-Time Public Transport Tracking System</span>
          <span>Powered by Spring Boot, PostgreSQL + PostGIS, Leaflet &amp; Geoapify</span>
        </div>
      </footer>
    </div>
  );
}
