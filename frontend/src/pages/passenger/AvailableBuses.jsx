import { AlertCircle, BusFront, Clock, Navigation, RefreshCw, Route as RouteIcon } from 'lucide-react';
import { useCallback, useEffect, useRef, useState } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom';
import { SkeletonCard } from '../../components/common/SkeletonCard';
import { StatusBadge } from '../../components/common/StatusBadge';
import { useAuth } from '../../hooks/useAuth';
import { useWebSocket } from '../../hooks/useWebSocket';
import { extractErrorMessage } from '../../services/api';
import { passengerService } from '../../services/passengerService';
import { formatDistance, formatPickupPolicy, formatRelativeTime } from '../../utils/formatters';

export function AvailableBuses() {
  const location = useLocation();
  const navigate = useNavigate();
  const { isAuthenticated } = useAuth();
  const { subscribe } = useWebSocket();

  const searchParams =
    location.state?.pickup && location.state?.destination
      ? location.state
      : (() => {
          try {
            const raw = sessionStorage.getItem('rt_passenger_search');
            return raw ? JSON.parse(raw) : null;
          } catch {
            return null;
          }
        })();

  const [buses, setBuses] = useState([]);
  const [loading, setLoading] = useState(true);
  const [, setRelativeTick] = useState(0);
  const [error, setError] = useState(null);
  const [startingTripId, setStartingTripId] = useState(null);
  const debounceRefreshRef = useRef(null);

  const pickup = searchParams?.pickup;
  const destination = searchParams?.destination;

  const performSearch = useCallback(async ({ silent = false } = {}) => {
    if (!pickup || !destination) return;
    if (!silent) {
      setLoading(true);
    }
    setError(null);
    try {
      const results = await passengerService.searchBuses(pickup, destination);
      setBuses(results || []);
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [pickup, destination]);

  useEffect(() => {
    performSearch();
  }, [performSearch]);

  // Keep Last Update timestamps fresh every 10 seconds
  useEffect(() => {
    const ticker = setInterval(() => setRelativeTick((n) => n + 1), 10000);
    return () => clearInterval(ticker);
  }, []);

  // Gentle 25s background auto-refresh for guest passengers (paused when tab is hidden)
  useEffect(() => {
    if (isAuthenticated || !pickup || !destination) return undefined;
    const interval = setInterval(() => {
      if (typeof document !== 'undefined' && document.hidden) return;
      performSearch({ silent: true });
    }, 25000);
    return () => clearInterval(interval);
  }, [isAuthenticated, pickup, destination, performSearch]);

  // Auto-refresh when backend pushes search invalidation events over STOMP (authenticated passengers)
  useEffect(() => {
    if (!isAuthenticated) return;
    const unsub = subscribe('/user/queue/search-updates', () => {
      if (debounceRefreshRef.current) clearTimeout(debounceRefreshRef.current);
      debounceRefreshRef.current = setTimeout(() => {
        performSearch({ silent: true });
      }, 1500);
    });
    return () => {
      unsub();
      if (debounceRefreshRef.current) clearTimeout(debounceRefreshRef.current);
    };
  }, [subscribe, performSearch, isAuthenticated]);

  if (!searchParams?.pickup || !searchParams?.destination) {
    return <Navigate to="/passenger/dashboard" replace />;
  }

  const handleTrackLive = async (bus) => {
    setStartingTripId(bus.tripId);
    setError(null);
    if (!isAuthenticated) {
      sessionStorage.setItem(
        'guest_active_tracking',
        JSON.stringify({
          tripId: bus.tripId,
          pickup: searchParams.pickup,
          destination: searchParams.destination,
        })
      );
      setStartingTripId(null);
      navigate(`/passenger/live-tracking?tripId=${bus.tripId}`);
      return;
    }

    try {
      const tracking = await passengerService.startTracking(
        bus.tripId,
        searchParams.pickup,
        searchParams.destination
      );
      navigate(`/passenger/live-tracking?trackingId=${tracking.trackingId}`, { state: { tracking } });
    } catch (err) {
      setError(extractErrorMessage(err));
      performSearch();
    } finally {
      setStartingTripId(null);
    }
  };

  return (
    <div className="space-y-5 sm:space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
        <div className="min-w-0">
          <h1 className="text-xl sm:text-2xl font-semibold text-[#0F172A]">Available Buses</h1>
          <p className="text-sm text-[#64748B] break-words mt-0.5">
            From <strong>{searchParams.pickup.name}</strong> to <strong>{searchParams.destination.name}</strong>
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2 shrink-0">
          <button
            type="button"
            onClick={performSearch}
            disabled={loading}
            className="flex-1 sm:flex-none px-4 min-h-[44px] sm:min-h-0 sm:h-10 rounded-lg border border-[#CBD5E1] bg-white hover:bg-slate-50 text-xs font-semibold inline-flex items-center justify-center gap-1.5 cursor-pointer"
          >
            <RefreshCw className={`w-3.5 h-3.5 ${loading ? 'animate-spin' : ''}`} />
            Refresh
          </button>
          <Link
            to="/passenger/dashboard"
            state={{ pickup: searchParams.pickup, destination: searchParams.destination }}
            className="flex-1 sm:flex-none px-4 min-h-[44px] sm:min-h-0 sm:h-10 rounded-lg bg-amber-50 text-[#D97706] text-xs font-semibold inline-flex items-center justify-center whitespace-nowrap"
          >
            Change Locations
          </Link>
        </div>
      </div>

      {error && (
        <div className="p-4 rounded-2xl bg-red-50 border border-red-200 text-sm text-[#DC2626] flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <span className="min-w-0 break-words">{error}</span>
          <button
            type="button"
            onClick={performSearch}
            className="w-full sm:w-auto px-3.5 py-2 rounded-lg bg-white border border-red-200 text-xs font-semibold cursor-pointer shrink-0"
          >
            Retry
          </button>
        </div>
      )}

      {loading ? (
        <div className="space-y-4">
          <SkeletonCard lines={4} />
          <SkeletonCard lines={4} />
        </div>
      ) : !error && buses.length === 0 ? (
        <div className="bg-white border border-[#E2E8F0] rounded-2xl p-6 sm:p-10 text-center space-y-3">
          <RouteIcon className="w-10 h-10 text-[#94A3B8] mx-auto" />
          <h2 className="text-lg font-semibold text-[#0F172A]">No Approaching Buses Found</h2>
          <p className="text-sm text-[#64748B] max-w-md mx-auto">
            No active buses with live GPS tracking are currently approaching your pickup point along a matching route
            to your destination. Make sure a driver has started an active trip on this route, or adjust your locations.
          </p>
          <Link
            to="/passenger/dashboard"
            state={{ pickup: searchParams.pickup, destination: searchParams.destination }}
            className="inline-flex items-center justify-center w-full sm:w-auto px-5 min-h-[44px] rounded-lg bg-[#F5A623] text-white text-sm font-semibold"
          >
            Modify Search
          </Link>
        </div>
      ) : (
        <div className="space-y-4">
          <p className="text-sm font-medium text-[#64748B]">
            Showing {buses.length} approaching bus{buses.length === 1 ? '' : 'es'} sorted by estimated arrival
          </p>

          <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
            {buses.map((bus) => (
              <div key={bus.tripId} className="bg-white border border-[#E2E8F0] rounded-2xl p-4 sm:p-6 min-w-0">
                {/* 1. Header Row */}
                <div className="flex items-start justify-between gap-3">
                  <div className="flex items-center gap-3 min-w-0 flex-1">
                    <div className="w-10 h-10 rounded-xl bg-amber-50 text-[#D97706] flex items-center justify-center shrink-0">
                      <BusFront className="w-5 h-5" />
                    </div>
                    <div className="min-w-0 flex-1">
                      <h3 className="text-base font-semibold text-[#0F172A] break-words">{bus.busName}</h3>
                      <p className="text-xs font-mono text-[#64748B] mt-0.5">{bus.registrationNumber}</p>
                    </div>
                  </div>
                  <StatusBadge status={bus.trackingStatus} />
                </div>

                {/* 2. Secondary Badges Row */}
                <div className="flex flex-wrap items-center gap-1.5 mt-2.5">
                  <StatusBadge status={bus.pickupEligibilityStatus} />
                  <span className="inline-flex items-center px-2.5 py-0.5 rounded-full text-xs font-medium bg-slate-100 text-slate-700 border border-slate-200 whitespace-nowrap">
                    {formatPickupPolicy(bus.pickupPolicy)}
                  </span>
                </div>

                {/* 3. Full-Width Route Block */}
                <div className="w-full mt-3 pt-3 border-t border-[#F1F5F9] space-y-1 text-xs sm:text-sm text-[#475569] min-w-0">
                  <p className="flex items-start gap-2 min-w-0">
                    <span className="w-2 h-2 rounded-full bg-emerald-500 mt-1.5 shrink-0" aria-hidden="true" />
                    <span className="break-words min-w-0">{bus.startName}</span>
                  </p>
                  <p className="flex items-start gap-2 min-w-0">
                    <span className="w-2 h-2 rounded-full bg-[#F5A623] mt-1.5 shrink-0" aria-hidden="true" />
                    <span className="break-words min-w-0">{bus.destinationName}</span>
                  </p>
                </div>

                {/* 4. Metrics Grid */}
                <div className="grid grid-cols-2 sm:grid-cols-3 gap-3 bg-[#F8F9FB] rounded-xl p-3.5 text-xs mt-3.5">
                  <div className="min-w-0">
                    <p className="text-[#64748B] flex items-center gap-1">
                      <Clock className="w-3.5 h-3.5 shrink-0" /> Approx. ETA
                    </p>
                    <p className="font-semibold text-[#0F172A] mt-0.5 break-words">
                      {bus.eta?.displayText || 'ETA unavailable'}
                    </p>
                  </div>
                  <div className="min-w-0">
                    <p className="text-[#64748B]">Road Distance</p>
                    <p className="font-semibold text-[#0F172A] mt-0.5">
                      {formatDistance(bus.eta?.remainingRoadDistanceMeters)}
                    </p>
                  </div>
                  <div className="min-w-0 col-span-2 sm:col-span-1">
                    <p className="text-[#64748B]">Last Update</p>
                    <p className="font-semibold text-[#0F172A] mt-0.5">{formatRelativeTime(bus.lastUpdatedAt)}</p>
                  </div>
                </div>

                {/* 5. Callout & Action */}
                <div className="text-xs space-y-2 mt-3.5">
                  <p className="text-[#0F172A] break-words">
                    <strong>Eligible Pickup:</strong> {bus.eligiblePickupName}{' '}
                    {bus.walkingDistanceMeters > 20 && `(~${Math.round(bus.walkingDistanceMeters)} m walk)`}
                  </p>
                  {bus.pickupGuidance && (
                    <p className="text-amber-800 bg-amber-50 border border-amber-200 rounded-xl p-3 sm:p-4 flex items-start gap-2">
                      <AlertCircle className="w-4 h-4 shrink-0 mt-0.5" />
                      <span className="min-w-0 break-words">{bus.pickupGuidance}</span>
                    </p>
                  )}
                </div>

                <div className="mt-4">
                  <button
                    type="button"
                    disabled={startingTripId === bus.tripId}
                    onClick={() => handleTrackLive(bus)}
                    className="w-full sm:w-auto sm:min-w-[160px] min-h-[44px] px-5 rounded-lg bg-[#F5A623] hover:bg-[#E09416] text-white text-sm font-semibold inline-flex items-center justify-center gap-2 disabled:opacity-60 cursor-pointer"
                  >
                    <Navigation className="w-4 h-4" />
                    {startingTripId === bus.tripId ? 'Opening Live Map...' : 'Track Live'}
                  </button>
                </div>
              </div>
            ))}
          </div>
        </div>
      )}
    </div>
  );
}
