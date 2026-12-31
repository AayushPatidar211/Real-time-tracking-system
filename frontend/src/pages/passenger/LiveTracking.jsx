import { AlertTriangle, Bell, Clock, Footprints, ListChecks, LogIn, Radio, StopCircle } from 'lucide-react';
import { useCallback, useEffect, useRef, useState } from 'react';
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router-dom';
import { ConfirmModal } from '../../components/common/ConfirmModal';
import { SkeletonCard } from '../../components/common/SkeletonCard';
import { StatusBadge } from '../../components/common/StatusBadge';
import { LiveTrackingMap } from '../../components/maps/LiveTrackingMap';
import { useAuth } from '../../hooks/useAuth';
import { useWebSocket } from '../../hooks/useWebSocket';
import { extractErrorMessage } from '../../services/api';
import { locationApiService, passengerService, pickupService } from '../../services/passengerService';
import { formatDistance, formatRelativeTime, formatSpeed } from '../../utils/formatters';
import { haversineMeters } from '../../utils/geoUtils';

function readGuestActiveTracking() {
  try {
    const raw = sessionStorage.getItem('guest_active_tracking');
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
}

export function LiveTracking() {
  const [searchParams] = useSearchParams();
  const location = useLocation();
  const navigate = useNavigate();
  const { isAuthenticated } = useAuth();
  const { subscribe } = useWebSocket();

  const trackingIdParam = searchParams.get('trackingId');
  const tripIdParam = searchParams.get('tripId');
  const initialStateTracking = location.state?.tracking || null;
  const [tracking, setTracking] = useState(initialStateTracking);
  const [loading, setLoading] = useState(!initialStateTracking);
  const [, setRelativeTick] = useState(0);
  const [error, setError] = useState(null);
  const [stopConfirmOpen, setStopConfirmOpen] = useState(false);
  const [pickupModalOpen, setPickupModalOpen] = useState(false);
  const [pickupNote, setPickupNote] = useState('');
  const [pickupSent, setPickupSent] = useState(null);
  const [walkingInfo, setWalkingInfo] = useState(null);
  const [busy, setBusy] = useState(false);
  const lastEtaRefreshRef = useRef(0);
  const hasTrackingRef = useRef(Boolean(initialStateTracking));

  useEffect(() => {
    hasTrackingRef.current = Boolean(tracking);
  }, [tracking]);

  // Keep relative GPS timestamps updating smoothly every 10 seconds
  useEffect(() => {
    const ticker = setInterval(() => setRelativeTick((n) => n + 1), 10000);
    return () => clearInterval(ticker);
  }, []);

  const loadTracking = useCallback(async ({ background = false } = {}) => {
    if (!background && !hasTrackingRef.current) {
      setLoading(true);
    }
    setError(null);
    const guestSaved = readGuestActiveTracking();

    try {
      if (isAuthenticated) {
        if (trackingIdParam) {
          const detail = await passengerService.getHistoryDetail(trackingIdParam);
          setTracking(detail);
        } else if (tripIdParam) {
          if (guestSaved?.tripId === tripIdParam && guestSaved?.pickup && guestSaved?.destination) {
            try {
              const started = await passengerService.startTracking(
                tripIdParam,
                guestSaved.pickup,
                guestSaved.destination
              );
              sessionStorage.removeItem('guest_active_tracking');
              setTracking(started);
              return;
            } catch {
              // Fall back to public snapshot if trip no longer allows starting history
            }
          }
          const snapshot = await passengerService.getPublicTripSnapshot(tripIdParam);
          setTracking(snapshot);
        } else {
          const activeList = await passengerService.getActiveTracking();
          setTracking(activeList?.[0] || null);
        }
        return;
      }

      // Guest mode: fetch public live tracking snapshot without invoking authenticated APIs
      const effectiveTripId = tripIdParam || guestSaved?.tripId;
      if (!effectiveTripId) {
        setTracking(null);
        return;
      }

      if (guestSaved?.tripId === effectiveTripId && guestSaved?.pickup && guestSaved?.destination) {
        const snapshot = await passengerService.getPublicLiveTracking({
          tripId: effectiveTripId,
          pickup: guestSaved.pickup,
          destination: guestSaved.destination,
        });
        setTracking(snapshot);
      } else {
        const snapshot = await passengerService.getPublicTripSnapshot(effectiveTripId);
        setTracking(snapshot);
      }
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [trackingIdParam, tripIdParam, isAuthenticated]);

  useEffect(() => {
    loadTracking({ background: Boolean(initialStateTracking) });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [loadTracking]);

  // Live STOMP subscriptions (only subscribe while trip is ACTIVE)
  useEffect(() => {
    if (!tracking?.tripId || tracking?.tripStatus !== 'ACTIVE') return undefined;

    const unsubLoc = subscribe(`/topic/trip/${tracking.tripId}/location`, (evt) => {
      if (!evt.accepted) return;
      setTracking((prev) =>
        prev
          ? {
              ...prev,
              busLat: evt.lat,
              busLon: evt.lon,
              busSpeed: evt.speed,
              busHeading: evt.heading,
              busAccuracy: evt.accuracy,
              gpsTrackingStatus: evt.trackingStatus,
              busProgressMeters: evt.routeProgressMeters,
              routeDeviationStatus: evt.routeDeviationStatus,
              lastUpdatedAt: evt.lastUpdatedAt,
            }
          : prev
      );

      // Refresh ETA from backend every ~30s during live movement
      const now = Date.now();
      if (now - lastEtaRefreshRef.current > 30000) {
        lastEtaRefreshRef.current = now;
        const refreshPromise =
          isAuthenticated && tracking.trackingId
            ? passengerService.getHistoryDetail(tracking.trackingId)
            : passengerService.getPublicLiveTracking({
                tripId: tracking.tripId,
                pickup: {
                  lat: tracking.pickupLat,
                  lon: tracking.pickupLon,
                  name: tracking.pickupName,
                },
                destination: {
                  lat: tracking.passengerDestinationLat,
                  lon: tracking.passengerDestinationLon,
                  name: tracking.passengerDestinationName,
                },
              });
        refreshPromise
          .then((fresh) => setTracking((prev) => (prev ? { ...prev, eta: fresh.eta } : fresh)))
          .catch(() => {});
      }
    });

    const unsubStatus = subscribe(`/topic/trip/${tracking.tripId}/status`, (evt) => {
      setTracking((prev) =>
        prev
          ? {
              ...prev,
              tripStatus: evt.status,
              interruptionReason: evt.interruptionReason,
              trackingLifecycleStatus:
                evt.status !== 'ACTIVE' ? 'BUS_TRIP_ENDED' : prev.trackingLifecycleStatus,
            }
          : prev
      );
    });

    const unsubTrackingStatus = subscribe(`/topic/trip/${tracking.tripId}/tracking-status`, (evt) => {
      setTracking((prev) => (prev ? { ...prev, gpsTrackingStatus: evt.trackingStatus } : prev));
    });

    const unsubRoute = subscribe(`/topic/trip/${tracking.tripId}/route`, (evt) => {
      setTracking((prev) =>
        prev
          ? {
              ...prev,
              routeVersion: evt.routeVersion,
              routeCoordinates: evt.coordinates,
              stops: evt.stops,
            }
          : prev
      );
    });

    const unsubPickup = isAuthenticated
      ? subscribe('/user/queue/pickup-requests', (evt) => {
          if (evt?.tripId === tracking.tripId) {
            setPickupSent(evt);
          }
        })
      : () => {};

    return () => {
      unsubLoc();
      unsubStatus();
      unsubTrackingStatus();
      unsubRoute();
      unsubPickup();
    };
  }, [
    tracking?.tripId,
    tracking?.tripStatus,
    tracking?.trackingId,
    tracking?.pickupLat,
    tracking?.pickupLon,
    tracking?.pickupName,
    tracking?.passengerDestinationLat,
    tracking?.passengerDestinationLon,
    tracking?.passengerDestinationName,
    isAuthenticated,
    subscribe,
  ]);

  const handleStopTracking = async () => {
    if (!isAuthenticated || !tracking?.trackingId) {
      sessionStorage.removeItem('guest_active_tracking');
      setStopConfirmOpen(false);
      navigate('/passenger/dashboard');
      return;
    }
    setBusy(true);
    try {
      await passengerService.stopTracking(tracking.trackingId);
      setStopConfirmOpen(false);
      navigate('/passenger/history');
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const handleSendPickupRequest = async (e) => {
    e.preventDefault();
    if (!tracking) return;
    setBusy(true);
    setError(null);
    try {
      const created = await pickupService.createRequest({
        tripId: tracking.tripId,
        lat: tracking.pickupLat,
        lon: tracking.pickupLon,
        pickupName: tracking.pickupName,
        note: pickupNote.trim() || undefined,
      });
      setPickupSent(created);
      setPickupModalOpen(false);
      setPickupNote('');
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const handleLoadWalkingRoute = async () => {
    if (!tracking) return;
    setError(null);

    const candidates = [
      ...(tracking.stops || []).map((s) => ({ lat: s.lat, lon: s.lon, name: s.stopName })),
      ...(tracking.approvedPickupPoints || []).map((p) => ({ lat: p.lat, lon: p.lon, name: p.locationName })),
    ].filter((pt) => pt.lat != null && pt.lon != null);

    if (candidates.length === 0) {
      setWalkingInfo({
        noRouteNeeded: true,
        message: 'No designated stop markers found nearby—board directly from your selected pickup location.',
      });
      return;
    }

    let nearest = null;
    let nearestDist = Infinity;
    for (const pt of candidates) {
      const d = haversineMeters(tracking.pickupLat, tracking.pickupLon, pt.lat, pt.lon);
      if (d < nearestDist) {
        nearestDist = d;
        nearest = pt;
      }
    }

    if (!nearest || nearestDist < 20) {
      setWalkingInfo({
        noRouteNeeded: true,
        stopName: nearest?.name || tracking.pickupName,
        distanceMeters: Math.round(nearestDist),
        message: `You are already at ${nearest?.name || tracking.pickupName} (< 20 m away).`,
      });
      return;
    }

    try {
      const walk = await locationApiService.walkingRoute(
        { lat: tracking.pickupLat, lon: tracking.pickupLon, name: tracking.pickupName },
        nearest
      );
      setWalkingInfo({ ...walk, stopName: nearest.name });
    } catch (err) {
      setError(extractErrorMessage(err));
    }
  };

  if (loading) {
    return <SkeletonCard lines={6} />;
  }

  if (!tracking) {
    return (
      <div className="bg-white border border-[#E2E8F0] rounded-xl p-10 text-center space-y-4">
        <Radio className="w-10 h-10 text-[#94A3B8] mx-auto" />
        <h1 className="text-xl font-semibold text-[#0F172A]">No Active Live Tracking</h1>
        <p className="text-sm text-[#64748B]">Search for approaching buses to open a live tracking session.</p>
        <Link
          to="/passenger/dashboard"
          className="inline-flex items-center justify-center px-5 h-11 rounded-lg bg-[#F5A623] text-white text-sm font-semibold"
        >
          Search Buses
        </Link>
      </div>
    );
  }

  const tripEnded = tracking.tripStatus !== 'ACTIVE';
  const trackingUnavailable = tracking.gpsTrackingStatus === 'UNAVAILABLE';
  const trackingDelayed = tracking.gpsTrackingStatus === 'DELAYED';
  const busPassedPickup =
    tracking.busProgressMeters != null &&
    tracking.pickupProgressMeters != null &&
    tracking.busProgressMeters > tracking.pickupProgressMeters + 120;

  return (
    <div className="space-y-5">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
        <div className="min-w-0">
          <h1 className="text-xl sm:text-2xl font-semibold text-[#0F172A] break-words">
            {tracking.busName} ({tracking.registrationNumber})
          </h1>
          <div className="flex flex-wrap items-center gap-1.5 mt-2">
            <StatusBadge status={tracking.gpsTrackingStatus} />
            <StatusBadge status={tracking.tripStatus} />
            {tracking.routeDeviationStatus && <StatusBadge status={tracking.routeDeviationStatus} />}
          </div>
          <p className="text-sm text-[#64748B] mt-2 break-words">
            {tracking.startName} → {tracking.destinationName}
          </p>
        </div>

        <div className="flex flex-col sm:flex-row flex-wrap gap-2.5 shrink-0">
          <Link
            to={`/passenger/trip-progress${tracking.trackingId ? `?trackingId=${tracking.trackingId}` : `?tripId=${tracking.tripId}`}`}
            state={{ tracking }}
            className="w-full sm:w-auto px-4 min-h-[44px] rounded-lg border border-[#CBD5E1] bg-white hover:bg-slate-50 text-sm font-semibold text-[#0F172A] inline-flex items-center justify-center gap-2"
          >
            <ListChecks className="w-4 h-4 text-[#D97706]" />
            Route Progress
          </Link>
          {!tripEnded && (
            <button
              type="button"
              onClick={() => setStopConfirmOpen(true)}
              className="w-full sm:w-auto px-4 min-h-[44px] rounded-lg border border-red-200 text-[#DC2626] hover:bg-red-50 text-sm font-semibold inline-flex items-center justify-center gap-2 cursor-pointer"
            >
              <StopCircle className="w-4 h-4" />
              Stop Tracking
            </button>
          )}
        </div>
      </div>

      {/* Lifecycle & Freshness Banners */}
      {tripEnded && (
        <div className="bg-slate-100 border border-slate-300 rounded-xl p-4 flex flex-wrap items-center justify-between gap-3">
          <div>
            <p className="text-sm font-semibold text-[#0F172A]">
              {tracking.tripStatus === 'INTERRUPTED'
                ? `Bus trip interrupted: ${tracking.interruptionReason || 'Operational issue'}`
                : 'This bus trip has ended.'}
            </p>
            <p className="text-xs text-[#64748B]">
              Ending the bus trip does not mark your personal journey as completed. Search for another bus if you still
              need a ride.
            </p>
          </div>
          <Link
            to="/passenger/dashboard"
            className="px-4 h-10 rounded-lg bg-[#F5A623] text-white text-xs font-semibold inline-flex items-center"
          >
            Search Buses Again
          </Link>
        </div>
      )}

      {!tripEnded && trackingUnavailable && (
        <div className="bg-red-50 border border-red-200 rounded-xl p-4 text-xs text-[#DC2626] flex items-start gap-2.5">
          <AlertTriangle className="w-4 h-4 shrink-0 mt-0.5" />
          <span>
            <strong>GPS Tracking Unavailable:</strong> No valid GPS updates received for over 120 seconds. Last known
            position is shown for reference only—do not rely on it as live.
          </span>
        </div>
      )}

      {!tripEnded && trackingDelayed && (
        <div className="bg-amber-50 border border-amber-200 rounded-xl p-4 text-xs text-amber-900 flex items-start gap-2.5">
          <AlertTriangle className="w-4 h-4 text-amber-600 shrink-0 mt-0.5" />
          <span>
            <strong>Tracking Delayed:</strong> Last update was {formatRelativeTime(tracking.lastUpdatedAt)}. ETA may be
            uncertain until live telemetry resumes.
          </span>
        </div>
      )}

      {!tripEnded && busPassedPickup && (
        <div className="bg-amber-50 border border-amber-200 rounded-xl p-4 text-xs text-amber-900">
          This bus appears to have passed your selected pickup location.
        </div>
      )}

      {error && <div className="p-3.5 rounded-xl bg-red-50 border border-red-200 text-xs text-[#DC2626]">{error}</div>}
      {pickupSent && (
        <div className="p-3.5 rounded-xl bg-emerald-50 border border-emerald-200 text-xs text-emerald-900">
          Pickup request sent ({pickupSent.status}). {pickupSent.disclaimer}
        </div>
      )}

      {/* 70% Map / 30% Info Panel */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-5 sm:gap-6 items-start">
        <div className="lg:col-span-8 min-w-0">
          <LiveTrackingMap
            tripKey={tracking.tripId}
            routeCoordinates={tracking.routeCoordinates}
            busLocation={
              !trackingUnavailable && tracking.busLat != null && tracking.busLon != null
                ? { lat: tracking.busLat, lon: tracking.busLon }
                : null
            }
            busLabel={`${tracking.busName} (${tracking.registrationNumber})`}
            pickup={{
              lat: tracking.pickupLat,
              lon: tracking.pickupLon,
              name: tracking.pickupName,
            }}
            destination={{
              lat: tracking.passengerDestinationLat,
              lon: tracking.passengerDestinationLon,
              name: tracking.passengerDestinationName,
            }}
            stops={tracking.stops}
            approvedPickupPoints={tracking.approvedPickupPoints}
            className="h-[50vh] min-h-[280px] sm:h-[420px] lg:h-[580px] w-full"
          />
        </div>

        <div className="lg:col-span-4 space-y-4 min-w-0">
          <div className="bg-white border border-[#E2E8F0] rounded-2xl p-4 sm:p-6 space-y-4">
            <div>
              <p className="text-xs text-[#64748B] flex items-center gap-1">
                <Clock className="w-3.5 h-3.5" /> Approximate ETA to Pickup
              </p>
              <p className="text-xl font-semibold text-[#0F172A] mt-0.5">
                {tracking.eta?.displayText || 'ETA unavailable'}
              </p>
              {tracking.eta?.reason && <p className="text-xs text-amber-700 mt-1">{tracking.eta.reason}</p>}
            </div>

            <div className="grid grid-cols-2 gap-3 text-xs bg-[#F8F9FB] rounded-xl p-3.5">
              <div className="min-w-0">
                <p className="text-[#64748B]">Remaining Distance</p>
                <p className="font-semibold text-[#0F172A] mt-0.5">
                  {formatDistance(tracking.eta?.remainingRoadDistanceMeters)}
                </p>
              </div>
              <div className="min-w-0">
                <p className="text-[#64748B]">Bus Speed</p>
                <p className="font-semibold text-[#0F172A] mt-0.5">{formatSpeed(tracking.busSpeed)}</p>
              </div>
              <div className="min-w-0">
                <p className="text-[#64748B]">To Destination</p>
                <p className="font-semibold text-[#0F172A] mt-0.5">
                  {formatDistance(tracking.eta?.remainingToDestinationMeters)}
                </p>
              </div>
              <div className="min-w-0">
                <p className="text-[#64748B]">Last Update</p>
                <p className="font-semibold text-[#0F172A] mt-0.5">{formatRelativeTime(tracking.lastUpdatedAt)}</p>
              </div>
            </div>

            <div className="text-xs space-y-1.5 pt-2 border-t border-[#F1F5F9] min-w-0">
              <p className="text-[#0F172A] break-words">
                <strong>Your Pickup:</strong> {tracking.pickupName}
              </p>
              <p className="text-[#0F172A] break-words">
                <strong>Destination:</strong> {tracking.passengerDestinationName}
              </p>
              {tracking.pickupGuidance && <p className="text-[#64748B] break-words">{tracking.pickupGuidance}</p>}
            </div>

            {!tripEnded && (
              <div className="space-y-2.5 pt-1">
                {isAuthenticated ? (
                  <button
                    type="button"
                    onClick={() => setPickupModalOpen(true)}
                    className="w-full h-11 rounded-lg bg-[#F5A623] hover:bg-[#E09416] text-white text-sm font-semibold inline-flex items-center justify-center gap-2 cursor-pointer"
                  >
                    <Bell className="w-4 h-4" />
                    Request Pickup
                  </button>
                ) : (
                  <button
                    type="button"
                    onClick={() =>
                      navigate('/passenger/login', {
                        state: { from: `${location.pathname}${location.search || `?tripId=${tracking.tripId}`}` },
                      })
                    }
                    className="w-full h-11 rounded-lg bg-amber-500 hover:bg-amber-600 text-white text-sm font-semibold inline-flex items-center justify-center gap-2 cursor-pointer"
                  >
                    <LogIn className="w-4 h-4" />
                    Login to Request Pickup
                  </button>
                )}
                <button
                  type="button"
                  onClick={handleLoadWalkingRoute}
                  className="w-full h-10 rounded-lg border border-[#CBD5E1] text-xs font-semibold text-[#0F172A] hover:bg-slate-50 inline-flex items-center justify-center gap-1.5 cursor-pointer"
                >
                  <Footprints className="w-4 h-4 text-[#D97706]" />
                  Check Walking Distance to Stop
                </button>
              </div>
            )}

            {walkingInfo && (
              <div className="text-xs bg-amber-50 text-[#0F172A] rounded-lg p-3">
                {walkingInfo.noRouteNeeded ? (
                  <span>{walkingInfo.message}</span>
                ) : (
                  <span>
                    Walk to <strong>{walkingInfo.stopName}</strong>:{' '}
                    <strong>{formatDistance(walkingInfo.distanceMeters)}</strong> (~
                    {Math.max(1, Math.round((walkingInfo.estimatedDurationSeconds || 60) / 60))} min walk)
                  </span>
                )}
              </div>
            )}
          </div>
        </div>
      </div>

      <ConfirmModal
        open={stopConfirmOpen}
        title="Stop Tracking This Bus?"
        message="This stops your passenger tracking session without affecting the bus trip."
        confirmLabel="Stop Tracking"
        danger
        loading={busy}
        onConfirm={handleStopTracking}
        onCancel={() => setStopConfirmOpen(false)}
      />

      {pickupModalOpen && (
        <div role="dialog" aria-modal="true" className="fixed inset-0 z-[1100] flex items-center justify-center bg-slate-900/50 p-3 sm:p-4">
          <form
            onSubmit={handleSendPickupRequest}
            className="bg-white rounded-2xl border border-[#E2E8F0] shadow-xl w-[calc(100%-1.5rem)] max-w-lg max-h-[90dvh] overflow-y-auto p-4 sm:p-6 space-y-4"
          >
            <h3 className="text-lg font-semibold text-[#0F172A]">Send Pickup Request</h3>
            <p className="text-xs text-[#64748B]">
              Let the driver know you are waiting at <strong>{tracking.pickupName}</strong>. Driver acknowledgement does
              not guarantee boarding or seat availability.
            </p>
            <div>
              <label htmlFor="pickupNote" className="block text-sm font-medium text-[#0F172A] mb-1.5">
                Optional Note (Landmark / Clothing)
              </label>
              <input
                id="pickupNote"
                type="text"
                maxLength={200}
                placeholder="Near petrol pump, blue shirt"
                value={pickupNote}
                onChange={(e) => setPickupNote(e.target.value)}
                className="w-full h-11 px-3.5 rounded-lg border border-[#CBD5E1] text-sm focus:border-[#F5A623] focus:outline-none"
              />
            </div>
            <div className="flex flex-col-reverse sm:flex-row sm:justify-end gap-2.5 sm:gap-3">
              <button
                type="button"
                onClick={() => setPickupModalOpen(false)}
                className="w-full sm:w-auto px-4 min-h-[44px] rounded-lg border border-[#CBD5E1] text-sm font-semibold cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="submit"
                disabled={busy}
                className="w-full sm:w-auto px-5 min-h-[44px] rounded-lg bg-[#F5A623] text-white text-sm font-semibold cursor-pointer"
              >
                {busy ? 'Sending...' : 'Send Request'}
              </button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
}
