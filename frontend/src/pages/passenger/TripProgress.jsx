import { ArrowLeft, CheckCircle2, Circle, MapPin } from 'lucide-react';
import { useEffect, useState } from 'react';
import { Link, useLocation, useSearchParams } from 'react-router-dom';
import { SkeletonCard } from '../../components/common/SkeletonCard';
import { StatusBadge } from '../../components/common/StatusBadge';
import { useAuth } from '../../hooks/useAuth';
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
  const trackingIdParam = searchParams.get('trackingId');
  const tripIdParam = searchParams.get('tripId');

  const [tracking, setTracking] = useState(location.state?.tracking || null);
  const [loading, setLoading] = useState(!location.state?.tracking);
  const [error, setError] = useState(null);

  useEffect(() => {
    if (location.state?.tracking) return;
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
  }, [trackingIdParam, tripIdParam, isAuthenticated, location.state?.tracking]);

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

  const timelineItems = [
    {
      label: `Pickup: ${tracking.pickupName}`,
      progress: pickupProg,
      kind: 'PICKUP',
      etaText: tracking.eta?.displayText,
    },
    ...(tracking.stops || [])
      .filter((s) => s.routeProgressMeters > pickupProg + 50 && s.routeProgressMeters < destProg - 50)
      .map((s) => ({
        label: `Stop ${s.stopOrder}: ${s.stopName}`,
        progress: s.routeProgressMeters,
        kind: 'STOP',
      })),
    {
      label: `Destination: ${tracking.passengerDestinationName}`,
      progress: destProg,
      kind: 'DESTINATION',
      etaText:
        tracking.eta?.etaAvailable && tracking.eta?.destinationEtaMinutes != null
          ? `Approx. ${tracking.eta.destinationEtaMinutes} mins from now`
          : null,
    },
  ];

  return (
    <div className="max-w-3xl space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <Link
            to={`/passenger/live-tracking${tracking.trackingId ? `?trackingId=${tracking.trackingId}` : `?tripId=${tracking.tripId}`}`}
            state={{ tracking }}
            className="inline-flex items-center gap-1.5 text-xs font-semibold text-[#D97706] hover:underline mb-2"
          >
            <ArrowLeft className="w-3.5 h-3.5" />
            Back to Live Map
          </Link>
          <h1 className="text-2xl font-semibold text-[#0F172A]">Route Progress Timeline</h1>
          <p className="text-sm text-[#64748B]">
            {tracking.busName} ({tracking.registrationNumber}) • {tracking.startName} → {tracking.destinationName}
          </p>
        </div>
        <StatusBadge status={tracking.gpsTrackingStatus} />
      </div>

      <div className="bg-white border border-[#E2E8F0] rounded-xl p-6 space-y-5">
        <div className="flex items-center justify-between text-xs text-[#64748B] pb-3 border-b border-[#E2E8F0]">
          <span>Current Bus Progress: {formatDistance(busProg)}</span>
          <span>Status: {tracking.tripStatus}</span>
        </div>

        <ol className="relative border-l-2 border-[#E2E8F0] ml-3 space-y-6">
          {timelineItems.map((item, idx) => {
            const passed = busProg >= item.progress - 50;
            return (
              <li key={idx} className="ml-6 relative">
                <span
                  className={`absolute -left-[33px] top-0.5 w-4 h-4 rounded-full flex items-center justify-center bg-white ${
                    passed ? 'text-[#16A34A]' : item.kind === 'PICKUP' ? 'text-[#D97706]' : 'text-[#94A3B8]'
                  }`}
                >
                  {passed ? (
                    <CheckCircle2 className="w-4 h-4" />
                  ) : item.kind === 'PICKUP' ? (
                    <MapPin className="w-4 h-4" />
                  ) : (
                    <Circle className="w-4 h-4" />
                  )}
                </span>
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <p className="text-sm font-semibold text-[#0F172A]">{item.label}</p>
                  <span className="text-xs text-[#64748B]">{formatDistance(item.progress)}</span>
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
