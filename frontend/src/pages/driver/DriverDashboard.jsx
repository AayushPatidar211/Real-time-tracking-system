import {
  Activity,
  Bus,
  CheckCircle2,
  MapPin,
  Navigation,
  Plus,
  Route as RouteIcon,
  Wifi,
} from 'lucide-react';
import { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { LocationPermissionCard } from '../../components/common/LocationPermissionCard';
import { SkeletonCard } from '../../components/common/SkeletonCard';
import { StatusBadge } from '../../components/common/StatusBadge';
import { useActiveTrip } from '../../hooks/useActiveTrip';
import { useAuth } from '../../hooks/useAuth';
import { useGeolocation } from '../../hooks/useGeolocation';
import { useWebSocket } from '../../hooks/useWebSocket';
import { extractErrorMessage } from '../../services/api';
import { busService } from '../../services/busService';
import { routeService } from '../../services/routeService';
import { tripService } from '../../services/tripService';
import { formatDistance, formatTimestamp } from '../../utils/formatters';

export function DriverDashboard() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const { activeTrip, loading: tripLoading, reload: reloadTrip } = useActiveTrip();
  const { position, isGpsUsable, isOnline, requestCurrentLocation } = useGeolocation();
  const { connected: wsConnected } = useWebSocket();

  const [buses, setBuses] = useState([]);
  const [routes, setRoutes] = useState([]);
  const [recentTrips, setRecentTrips] = useState([]);
  const [loadingData, setLoadingData] = useState(true);
  const [selectedBusId, setSelectedBusId] = useState('');
  const [selectedRouteId, setSelectedRouteId] = useState('');
  const [starting, setStarting] = useState(false);
  const [startError, setStartError] = useState(null);

  const loadDashboardData = useCallback(async () => {
    setLoadingData(true);
    try {
      const [busList, routeList, historyPage] = await Promise.all([
        busService.getMyBuses(),
        routeService.getMyRoutes(),
        tripService.getHistory(0, 5),
      ]);
      setBuses(busList || []);
      setRoutes((routeList || []).filter((r) => r.confirmed));
      setRecentTrips(historyPage?.content || []);
      if (busList?.length && !selectedBusId) {
        const freeBus = busList.find((b) => !b.inActiveTrip) || busList[0];
        setSelectedBusId(freeBus.id);
      }
      const confirmedRoutes = (routeList || []).filter((r) => r.confirmed);
      if (confirmedRoutes.length && !selectedRouteId) {
        setSelectedRouteId(confirmedRoutes[0].id);
      }
    } catch {
      // handled in UI states
    } finally {
      setLoadingData(false);
    }
  }, [selectedBusId, selectedRouteId]);

  useEffect(() => {
    loadDashboardData();
  }, [loadDashboardData]);

  const handleStartTrip = async (e) => {
    e.preventDefault();
    setStartError(null);
    if (!selectedBusId || !selectedRouteId) {
      setStartError('Please select a registered bus and a confirmed route.');
      return;
    }

    setStarting(true);
    try {
      let currentPos = position;
      if (!currentPos || !isGpsUsable) {
        currentPos = await requestCurrentLocation();
      }
      const sessionId = crypto.randomUUID ? crypto.randomUUID() : String(Date.now());
      sessionStorage.setItem('rt_driver_tracking_session', sessionId);
      sessionStorage.setItem('rt_driver_seq', '0');

      await tripService.startTrip({
        busId: selectedBusId,
        routeId: selectedRouteId,
        lat: currentPos.lat,
        lon: currentPos.lon,
        accuracy: currentPos.accuracy ?? 25,
        speed: currentPos.speed,
        heading: currentPos.heading,
        trackingSessionId: sessionId,
        clientTimestamp: new Date().toISOString(),
      });
      await reloadTrip();
      navigate('/driver/active-trip');
    } catch (err) {
      setStartError(extractErrorMessage(err, 'Unable to start trip. Ensure GPS is enabled and accurate.'));
    } finally {
      setStarting(false);
    }
  };

  return (
    <div className="space-y-6">
      {/* Welcome Header */}
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-semibold text-[#0F172A]">Welcome, {user?.fullName}</h1>
          <p className="text-sm text-[#64748B]">Manage your registered buses, confirmed routes, and live GPS trips.</p>
        </div>
        <div className="flex items-center gap-2">
          <Link
            to="/driver/buses/new"
            className="inline-flex items-center gap-1.5 px-4 h-10 rounded-lg border border-[#CBD5E1] bg-white hover:bg-slate-50 text-sm font-semibold text-[#0F172A]"
          >
            <Plus className="w-4 h-4" />
            Add Bus
          </Link>
          <Link
            to="/driver/routes/new"
            className="inline-flex items-center gap-1.5 px-4 h-10 rounded-lg bg-[#1677FF] hover:bg-[#0958D9] text-white text-sm font-semibold"
          >
            <RouteIcon className="w-4 h-4" />
            Create Route
          </Link>
        </div>
      </div>

      {/* Location permission */}
      <LocationPermissionCard requireForDriver />

      {/* Status Row */}
      <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
        <div className="bg-white border border-[#E2E8F0] rounded-xl p-5 flex items-center gap-3.5">
          <div className="w-10 h-10 rounded-lg bg-[#EAF2FF] text-[#1677FF] flex items-center justify-center">
            <MapPin className="w-5 h-5" />
          </div>
          <div>
            <p className="text-xs text-[#64748B]">GPS Status</p>
            <p className="text-sm font-semibold text-[#0F172A]">
              {isGpsUsable ? `Ready (~${Math.round(position?.accuracy || 0)}m)` : 'Permission / Signal Needed'}
            </p>
          </div>
        </div>

        <div className="bg-white border border-[#E2E8F0] rounded-xl p-5 flex items-center gap-3.5">
          <div className="w-10 h-10 rounded-lg bg-[#EAF2FF] text-[#1677FF] flex items-center justify-center">
            <Wifi className="w-5 h-5" />
          </div>
          <div>
            <p className="text-xs text-[#64748B]">Network &amp; Live Stream</p>
            <p className="text-sm font-semibold text-[#0F172A]">
              {isOnline ? (wsConnected ? 'Online • STOMP Connected' : 'Online • Connecting...') : 'Offline'}
            </p>
          </div>
        </div>

        <div className="bg-white border border-[#E2E8F0] rounded-xl p-5 flex items-center gap-3.5">
          <div className="w-10 h-10 rounded-lg bg-[#EAF2FF] text-[#1677FF] flex items-center justify-center">
            <Bus className="w-5 h-5" />
          </div>
          <div>
            <p className="text-xs text-[#64748B]">Registered Fleet</p>
            <p className="text-sm font-semibold text-[#0F172A]">
              {buses.length} Bus{buses.length === 1 ? '' : 'es'} • {routes.length} Confirmed Route{routes.length === 1 ? '' : 's'}
            </p>
          </div>
        </div>
      </div>

      {/* Active Trip OR Start Trip Card */}
      {tripLoading || loadingData ? (
        <SkeletonCard lines={4} />
      ) : activeTrip ? (
        <div className="bg-white border-2 border-[#1677FF] rounded-xl p-6 flex flex-col md:flex-row md:items-center justify-between gap-4">
          <div className="space-y-2">
            <div className="flex items-center gap-2">
              <StatusBadge status={activeTrip.status} />
              <StatusBadge status={activeTrip.trackingStatus} />
              <StatusBadge status={activeTrip.routeDeviationStatus} />
            </div>
            <h2 className="text-lg font-semibold text-[#0F172A]">
              {activeTrip.busName} ({activeTrip.registrationNumber})
            </h2>
            <p className="text-sm text-[#64748B]">
              {activeTrip.startName} → {activeTrip.destinationName}
            </p>
            <p className="text-xs text-[#64748B]">Started {formatTimestamp(activeTrip.startedAt)}</p>
          </div>
          <Link
            to="/driver/active-trip"
            className="inline-flex items-center justify-center gap-2 px-5 h-11 rounded-lg bg-[#1677FF] hover:bg-[#0958D9] text-white text-sm font-semibold shrink-0"
          >
            <Navigation className="w-4 h-4" />
            Resume Active Trip
          </Link>
        </div>
      ) : (
        <div className="bg-white border border-[#E2E8F0] rounded-xl p-6 space-y-4">
          <div className="flex items-center gap-2.5">
            <Activity className="w-5 h-5 text-[#1677FF]" />
            <h2 className="text-lg font-semibold text-[#0F172A]">Start a New Trip</h2>
          </div>

          {buses.length === 0 || routes.length === 0 ? (
            <div className="bg-[#F5F7FA] border border-[#E2E8F0] rounded-lg p-4 text-sm text-[#64748B] space-y-2">
              <p>
                {buses.length === 0
                  ? 'You have not registered any buses yet.'
                  : 'You do not have any confirmed routes yet.'}
              </p>
              <div className="flex flex-wrap gap-3">
                {buses.length === 0 && (
                  <Link to="/driver/buses/new" className="text-[#1677FF] font-semibold hover:underline">
                    Register a Bus →
                  </Link>
                )}
                {routes.length === 0 && (
                  <Link to="/driver/routes/new" className="text-[#1677FF] font-semibold hover:underline">
                    Create &amp; Confirm a Route →
                  </Link>
                )}
              </div>
            </div>
          ) : (
            <form onSubmit={handleStartTrip} className="grid grid-cols-1 md:grid-cols-3 gap-4 items-end">
              <div>
                <label htmlFor="busSelect" className="block text-sm font-medium text-[#0F172A] mb-1.5">
                  Select Bus
                </label>
                <select
                  id="busSelect"
                  value={selectedBusId}
                  onChange={(e) => setSelectedBusId(e.target.value)}
                  className="w-full h-11 px-3 rounded-lg border border-[#CBD5E1] text-sm bg-white focus:border-[#1677FF] focus:outline-none"
                >
                  {buses.map((bus) => (
                    <option key={bus.id} value={bus.id}>
                      {bus.busName} ({bus.registrationNumber})
                    </option>
                  ))}
                </select>
              </div>

              <div>
                <label htmlFor="routeSelect" className="block text-sm font-medium text-[#0F172A] mb-1.5">
                  Select Confirmed Route
                </label>
                <select
                  id="routeSelect"
                  value={selectedRouteId}
                  onChange={(e) => setSelectedRouteId(e.target.value)}
                  className="w-full h-11 px-3 rounded-lg border border-[#CBD5E1] text-sm bg-white focus:border-[#1677FF] focus:outline-none"
                >
                  {routes.map((route) => (
                    <option key={route.id} value={route.id}>
                      {route.routeName} ({formatDistance(route.distanceMeters)})
                    </option>
                  ))}
                </select>
              </div>

              <button
                type="submit"
                disabled={starting || !isOnline}
                className="h-11 px-5 rounded-lg bg-[#1677FF] hover:bg-[#0958D9] text-white text-sm font-semibold inline-flex items-center justify-center gap-2 disabled:opacity-60 cursor-pointer"
              >
                <CheckCircle2 className="w-4 h-4" />
                {starting ? 'Starting Trip...' : 'Start Trip'}
              </button>
            </form>
          )}

          {startError && (
            <div className="p-3 rounded-lg bg-red-50 border border-red-200 text-xs text-[#DC2626]">{startError}</div>
          )}
        </div>
      )}

      {/* Recent Trip History */}
      <div className="bg-white border border-[#E2E8F0] rounded-xl p-6 space-y-4">
        <div className="flex items-center justify-between">
          <h2 className="text-lg font-semibold text-[#0F172A]">Recent Trips</h2>
          <Link to="/driver/history" className="text-sm font-semibold text-[#1677FF] hover:underline">
            View All
          </Link>
        </div>

        {recentTrips.length === 0 ? (
          <p className="text-sm text-[#64748B]">No completed or past trips recorded yet.</p>
        ) : (
          <div className="divide-y divide-[#E2E8F0]">
            {recentTrips.map((t) => (
              <div key={t.id} className="py-3 flex flex-wrap items-center justify-between gap-3">
                <div>
                  <p className="text-sm font-semibold text-[#0F172A]">
                    {t.busName} ({t.registrationNumber})
                  </p>
                  <p className="text-xs text-[#64748B]">
                    {t.startName} → {t.destinationName} • {formatTimestamp(t.startedAt)}
                  </p>
                </div>
                <StatusBadge status={t.status} />
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}
