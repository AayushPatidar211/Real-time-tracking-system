import { ArrowLeft, BusFront, CheckCircle2, Circle, MapPin } from 'lucide-react';
import { useEffect, useState } from 'react';
import { Link, useLocation, useSearchParams } from 'react-router-dom';
import { SkeletonCard } from '../../components/common/SkeletonCard';
import { StatusBadge } from '../../components/common/StatusBadge';
import { useAuth } from '../../hooks/useAuth';
import { useWebSocket } from '../../hooks/useWebSocket';
import { extractErrorMessage } from '../../services/api';
import { passengerService } from '../../services/passengerService';
import { formatDistance } from '../../utils/formatters';

function readGuestActiveTracking() {
  try {
    const raw = sessionStorage.getItem('guest_active_tracking');
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
}

export function TripProgress() {
  const [searchParams] = useSearchParams();
  const location = useLocation();
  const { isAuthenticated } = useAuth();
  const { subscribe } = useWebSocket();
  const trackingIdParam = searchParams.get('trackingId');
  const tripIdParam = searchParams.get('tripId');

  const initialStateTracking = location.state?.tracking || null;
  const [tracking, setTracking] = useState(initialStateTracking);
  const [loading, setLoading] = useState(!initialStateTracking);
  const [error, setError] = useState(null);

  useEffect(() => {
    if (initialStateTracking) return undefined;
    const load = async () => {
      setLoading(true);
      const guestSaved = readGuestActiveTracking();
      try {
        if (isAuthenticated) {
          if (trackingIdParam) {
            setTracking(await passengerService.getHistoryDetail(trackingIdParam));
          } else if (tripIdParam) {
            setTracking(await passengerService.getPublicTripSnapshot(tripIdParam));
          } else {
            const active = await passengerService.getActiveTracking();
            setTracking(active?.[0] || null);
          }
          return;
        }

        const effectiveTripId = tripIdParam || guestSaved?.tripId;
        if (!effectiveTripId) {
          setTracking(null);
          return;
        }
        if (guestSaved?.tripId === effectiveTripId && guestSaved?.pickup && guestSaved?.destination) {
          setTracking(
            await passengerService.getPublicLiveTracking({
              tripId: effectiveTripId,
              pickup: guestSaved.pickup,
              destination: guestSaved.destination,
            })
          );
        } else {
          setTracking(await passengerService.getPublicTripSnapshot(effectiveTripId));
        }
      } catch (err) {
        setError(extractErrorMessage(err));
      } finally {
        setLoading(false);
      }
    };
    load();
  }, [trackingIdParam, tripIdParam, isAuthenticated, initialStateTracking]);

  // Real-time STOMP updates while the bus trip is ACTIVE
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
              gpsTrackingStatus: evt.trackingStatus,
              busProgressMeters: evt.routeProgressMeters,
              routeDeviationStatus: evt.routeDeviationStatus,
              lastUpdatedAt: evt.lastUpdatedAt,
            }
          : prev
      );
    });

    const unsubStatus = subscribe(`/topic/trip/${tracking.tripId}/status`, (evt) => {
      setTracking((prev) =>
        prev
          ? {
              ...prev,
              tripStatus: evt.status,
              interruptionReason: evt.interruptionReason,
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

    return () => {
      unsubLoc();
      unsubStatus();
      unsubTrackingStatus();
      unsubRoute();
    };
  }, [tracking?.tripId, tracking?.tripStatus, subscribe]);

  if (loading) return <SkeletonCard lines={6} />;

  if (!tracking) {
    return (
      <div className="bg-white border border-[#E2E8F0] rounded-xl p-8 text-center space-y-3">
        <p className="text-sm text-[#64748B]">{error || 'No active tracking session found.'}</p>
        <Link to="/passenger/dashboard" className="text-sm font-semibold text-[#D97706] hover:underline">
          Search Buses
        </Link>
      </div>
    );
  }

  const busProg = tracking.busProgressMeters || 0;
  const pickupProg = tracking.pickupProgressMeters || 0;
  const destProg = tracking.destinationProgressMeters || 0;

  const stopsBeforePickup = (tracking.stops || [])
    .filter((s) => s.routeProgressMeters <= pickupProg - 50)
    .map((s) => ({
      label: `Stop ${s.stopOrder}: ${s.stopName}`,
      progress: s.routeProgressMeters,
      kind: 'APPROACHING_STOP',
    }));

  const stopsBetween = (tracking.stops || [])
    .filter((s) => s.routeProgressMeters > pickupProg + 50 && s.routeProgressMeters < destProg - 50)
    .map((s) => ({
      label: `Stop ${s.stopOrder}: ${s.stopName}`,
      progress: s.routeProgressMeters,
      kind: 'STOP',
    }));

  const rawItems = [
    ...stopsBeforePickup,
    {
      label: `Your Pickup: ${tracking.pickupName}`,
      progress: pickupProg,
      kind: 'PICKUP',
      etaText: tracking.eta?.displayText,
    },
    ...stopsBetween,
    {
      label: `Your Destination: ${tracking.passengerDestinationName}`,
      progress: destProg,
      kind: 'DESTINATION',
      etaText:
        tracking.eta?.etaAvailable && tracking.eta?.destinationEtaMinutes != null
          ? `Approx. ${tracking.eta.destinationEtaMinutes} mins from now`
          : null,
    },
  ].sort((a, b) => a.progress - b.progress);

  // Insert a visual current-bus-location marker when the trip is active
  const timelineItems = [...rawItems];
  if (tracking.tripStatus === 'ACTIVE') {
    const insertIdx = timelineItems.findIndex((item) => item.progress >= busProg);
    const busItem = {
      label: `Current Bus Location (${tracking.busName})`,
      progress: busProg,
      kind: 'BUS',
      etaText: null,
    };
    if (insertIdx === -1) {
      timelineItems.push(busItem);
    } else {
      timelineItems.splice(insertIdx, 0, busItem);
    }
  }

  return (
    <div className="max-w-3xl space-y-5 sm:space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
        <div className="min-w-0">
          <Link
            to={`/passenger/live-tracking${tracking.trackingId ? `?trackingId=${tracking.trackingId}` : `?tripId=${tracking.tripId}`}`}
            state={{ tracking }}
            className="inline-flex items-center gap-1.5 text-xs font-semibold text-[#D97706] hover:underline mb-2"
          >
            <ArrowLeft className="w-3.5 h-3.5" />
            Back to Live Map
          </Link>
          <h1 className="text-xl sm:text-2xl font-semibold text-[#0F172A]">Route Progress Timeline</h1>
          <p className="text-sm text-[#64748B] break-words">
            {tracking.busName} ({tracking.registrationNumber}) • {tracking.startName} → {tracking.destinationName}
          </p>
        </div>
        <div className="self-start sm:self-center">
          <StatusBadge status={tracking.gpsTrackingStatus} />
        </div>
      </div>

      <div className="bg-white border border-[#E2E8F0] rounded-2xl p-4 sm:p-6 space-y-5">
        <div className="flex items-center justify-between text-xs text-[#64748B] pb-3 border-b border-[#E2E8F0]">
          <span>Current Bus Progress: {formatDistance(busProg)}</span>
          <span>Status: {tracking.tripStatus}</span>
        </div>

        <ol className="relative border-l-2 border-[#E2E8F0] ml-3 space-y-6">
          {timelineItems.map((item, idx) => {
            const isBus = item.kind === 'BUS';
            const passed = !isBus && busProg >= item.progress + 50;
            const aheadDist = !isBus && item.progress > busProg ? item.progress - busProg : null;

            return (
              <li key={`${item.kind}-${idx}-${item.label}`} className="ml-6 relative">
                <span
                  className={`absolute -left-[33px] top-0.5 w-4 h-4 rounded-full flex items-center justify-center bg-white ${
                    isBus
                      ? 'text-[#F5A623]'
                      : passed
                        ? 'text-[#16A34A]'
                        : item.kind === 'PICKUP'
                          ? 'text-[#D97706]'
                          : 'text-[#94A3B8]'
                  }`}
                >
                  {isBus ? (
                    <BusFront className="w-4 h-4" />
                  ) : passed ? (
                    <CheckCircle2 className="w-4 h-4" />
                  ) : item.kind === 'PICKUP' ? (
                    <MapPin className="w-4 h-4" />
                  ) : (
                    <Circle className="w-4 h-4" />
                  )}
                </span>
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="flex flex-wrap items-center gap-2">
                    <p className={`text-sm font-semibold ${isBus ? 'text-[#D97706]' : 'text-[#0F172A]'}`}>
                      {item.label}
                    </p>
                    {passed && (
                      <span className="text-[11px] font-medium px-2 py-0.5 rounded-full bg-emerald-50 text-emerald-700">
                        Passed
                      </span>
                    )}
                    {item.kind === 'APPROACHING_STOP' && !passed && (
                      <span className="text-[11px] font-medium px-2 py-0.5 rounded-full bg-amber-50 text-[#D97706]">
                        Before Pickup
                      </span>
                    )}
                  </div>
                  <span className="text-xs text-[#64748B]">
                    {aheadDist != null && aheadDist > 30
                      ? `${formatDistance(aheadDist)} from bus (${formatDistance(item.progress)})`
                      : formatDistance(item.progress)}
                  </span>
                </div>
                {item.etaText && <p className="text-xs text-[#D97706] mt-0.5">{item.etaText}</p>}
              </li>
            );
          })}
        </ol>
      </div>
    </div>
  );
}
