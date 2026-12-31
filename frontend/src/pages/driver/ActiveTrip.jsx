import { AlertTriangle, Clock, Gauge, Navigation, StopCircle, Wifi } from 'lucide-react';
import { useCallback, useEffect, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ConfirmModal } from '../../components/common/ConfirmModal';
import { SkeletonCard } from '../../components/common/SkeletonCard';
import { StatusBadge } from '../../components/common/StatusBadge';
import { LiveTrackingMap } from '../../components/maps/LiveTrackingMap';
import { useActiveTrip } from '../../hooks/useActiveTrip';
import { useGeolocation } from '../../hooks/useGeolocation';
import { useWebSocket } from '../../hooks/useWebSocket';
import { extractErrorMessage } from '../../services/api';
import { tripService } from '../../services/tripService';
import { formatDistance, formatRelativeTime, formatSpeed, formatTimestamp } from '../../utils/formatters';

export function ActiveTrip() {
  const navigate = useNavigate();
  const { activeTrip, setActiveTrip, loading, reload } = useActiveTrip();
  const { startWatching, stopWatching, requestCurrentLocation, isOnline, gpsError } = useGeolocation();
  const { connected: wsConnected, subscribe, publish } = useWebSocket();

  const [elapsedSeconds, setElapsedSeconds] = useState(0);
  const [, setRelativeTick] = useState(0);
  const [confirmStopOpen, setConfirmStopOpen] = useState(false);
  const [interruptOpen, setInterruptOpen] = useState(false);
  const [interruptReason, setInterruptReason] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const [lastRejection, setLastRejection] = useState(null);

  const lastSentAtRef = useRef(0);
  const latestPositionRef = useRef(null);
  const wakeLockRef = useRef(null);
  const sessionIdRef = useRef(
    sessionStorage.getItem('rt_driver_tracking_session') ||
      (() => {
        const id = crypto.randomUUID ? crypto.randomUUID() : String(Date.now());
        sessionStorage.setItem('rt_driver_tracking_session', id);
        return id;
      })()
  );
  const seqRef = useRef(Number(sessionStorage.getItem('rt_driver_seq') || '0'));

  // Sync tracking session ID and monotonic sequence number with persisted trip state
  useEffect(() => {
    if (!activeTrip?.id) return;
    if (activeTrip.trackingSessionId && activeTrip.trackingSessionId !== sessionIdRef.current) {
      sessionIdRef.current = activeTrip.trackingSessionId;
      sessionStorage.setItem('rt_driver_tracking_session', activeTrip.trackingSessionId);
      seqRef.current = activeTrip.lastSequenceNumber || 0;
    } else if ((activeTrip.lastSequenceNumber || 0) > seqRef.current) {
      seqRef.current = activeTrip.lastSequenceNumber;
    }
    sessionStorage.setItem('rt_driver_seq', String(seqRef.current));

    if (activeTrip.latestLat != null && activeTrip.latestLon != null && !latestPositionRef.current) {
      latestPositionRef.current = {
        lat: activeTrip.latestLat,
        lon: activeTrip.latestLon,
        accuracy: activeTrip.latestAccuracy ?? 25,
        speed: activeTrip.latestSpeed ?? 0,
        heading: activeTrip.latestHeading ?? null,
        timestamp: Date.now(),
      };
    }
  }, [
    activeTrip?.id,
    activeTrip?.trackingSessionId,
    activeTrip?.lastSequenceNumber,
    activeTrip?.latestLat,
    activeTrip?.latestLon,
    activeTrip?.latestAccuracy,
    activeTrip?.latestSpeed,
    activeTrip?.latestHeading,
  ]);

  // Elapsed duration clock & 10-second relative timestamp refresh ticker
  useEffect(() => {
    if (!activeTrip?.startedAt) return;
    const updateElapsed = () => {
      setElapsedSeconds(Math.max(0, Math.floor((Date.now() - new Date(activeTrip.startedAt).getTime()) / 1000)));
    };
    updateElapsed();
    const timer = setInterval(updateElapsed, 1000);
    const relTimer = setInterval(() => setRelativeTick((n) => n + 1), 10000);
    return () => {
      clearInterval(timer);
      clearInterval(relTimer);
    };
  }, [activeTrip?.startedAt]);

  // Screen Wake Lock so mobile/driver screens stay awake while actively driving
  useEffect(() => {
    if (!activeTrip?.id || typeof navigator === 'undefined' || !navigator.wakeLock?.request) {
      return undefined;
    }
    let cancelled = false;
    const acquireWakeLock = async () => {
      try {
        if (cancelled || document.visibilityState !== 'visible') return;
        wakeLockRef.current = await navigator.wakeLock.request('screen');
      } catch {
        // Wake lock rejected or unsupported; continue gracefully
      }
    };
    acquireWakeLock();
    const handleVisibility = () => {
      if (document.visibilityState === 'visible') {
        acquireWakeLock();
      }
    };
    document.addEventListener('visibilitychange', handleVisibility);
    return () => {
      cancelled = true;
      document.removeEventListener('visibilitychange', handleVisibility);
      wakeLockRef.current?.release?.().catch(() => {});
      wakeLockRef.current = null;
    };
  }, [activeTrip?.id]);

  // Subscribe to trip updates & errors on STOMP
  useEffect(() => {
    if (!activeTrip?.id) return;
    const unsubLocation = subscribe(`/topic/trip/${activeTrip.id}/location`, (evt) => {
      if (!evt.accepted) return;
      setLastRejection(null);
      setActiveTrip((prev) =>
        prev
          ? {
              ...prev,
              latestLat: evt.lat,
              latestLon: evt.lon,
              latestSpeed: evt.speed,
              latestHeading: evt.heading,
              latestAccuracy: evt.accuracy,
              trackingStatus: evt.trackingStatus,
              routeProgressMeters: evt.routeProgressMeters,
              currentSegmentIndex: evt.currentSegmentIndex,
              routeDeviationStatus: evt.routeDeviationStatus,
              lastUpdatedAt: evt.lastUpdatedAt,
            }
          : prev
      );
    });

    const unsubTracking = subscribe(`/topic/trip/${activeTrip.id}/tracking-status`, (evt) => {
      setActiveTrip((prev) => (prev ? { ...prev, trackingStatus: evt.trackingStatus } : prev));
    });

    const unsubErrors = subscribe('/user/queue/errors', (errEvt) => {
      if (errEvt?.message) setLastRejection(errEvt.message);
    });

    if (wsConnected) {
      publish(`/app/trip/${activeTrip.id}/sync`, {});
    }

    return () => {
      unsubLocation();
      unsubTracking();
      unsubErrors();
    };
  }, [activeTrip?.id, wsConnected, subscribe, publish, setActiveTrip]);

  // Continuous GPS watch & throttled STOMP/REST publishing (every ~4 seconds)
  const sendGpsSample = useCallback(
    async (coords, { force = false } = {}) => {
      if (!activeTrip?.id) return;
      latestPositionRef.current = coords;
      const now = Date.now();
      if (!force && now - lastSentAtRef.current < 4000) return;
      lastSentAtRef.current = now;

      seqRef.current += 1;
      sessionStorage.setItem('rt_driver_seq', String(seqRef.current));

      const payload = {
        lat: coords.lat,
        lon: coords.lon,
        accuracy: coords.accuracy,
        speed: coords.speed,
        heading: coords.heading,
        sequenceNumber: seqRef.current,
        trackingSessionId: sessionIdRef.current,
        clientTimestamp: new Date(coords.timestamp || now).toISOString(),
      };

      const sentViaWs = publish(`/app/trip/${activeTrip.id}/location`, payload);
      if (!sentViaWs && navigator.onLine) {
        try {
          const evt = await tripService.sendLocationRest(activeTrip.id, payload);
          if (evt?.accepted) {
            setActiveTrip((prev) =>
              prev
                ? {
                    ...prev,
                    latestLat: evt.lat,
                    latestLon: evt.lon,
                    latestSpeed: evt.speed,
                    latestAccuracy: evt.accuracy,
                    trackingStatus: evt.trackingStatus,
                    routeDeviationStatus: evt.routeDeviationStatus,
                    routeProgressMeters: evt.routeProgressMeters,
                    lastUpdatedAt: evt.lastUpdatedAt,
                  }
                : prev
            );
          } else if (evt?.rejectionReason) {
            setLastRejection(evt.rejectionReason);
          }
        } catch {
          // Will retry on next watcher callback
        }
      }
    },
    [activeTrip?.id, publish, setActiveTrip]
  );

  useEffect(() => {
    if (!activeTrip?.id) return;
    startWatching(sendGpsSample);
    return () => stopWatching();
  }, [activeTrip?.id, startWatching, stopWatching, sendGpsSample]);

  // Stationary GPS heartbeat every 13s so stopped buses do not become DELAYED / UNAVAILABLE
  useEffect(() => {
    if (!activeTrip?.id || !isOnline) return undefined;
    const heartbeat = setInterval(async () => {
      if (Date.now() - lastSentAtRef.current < 12000) return;
      try {
        const freshPos = await requestCurrentLocation();
        if (freshPos) {
          await sendGpsSample(freshPos, { force: true });
          return;
        }
      } catch {
        // Fall back to last valid coordinates if OS did not emit a fresh fix
      }
      if (latestPositionRef.current) {
        await sendGpsSample({ ...latestPositionRef.current, timestamp: Date.now(), speed: 0 }, { force: true });
      }
    }, 13000);
    return () => clearInterval(heartbeat);
  }, [activeTrip?.id, isOnline, requestCurrentLocation, sendGpsSample]);

  const handleStopTrip = async () => {
    setBusy(true);
    setError(null);
    try {
      stopWatching();
      await tripService.stopTrip(activeTrip.id);
      setConfirmStopOpen(false);
      setActiveTrip(null);
      navigate('/driver/history');
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const handleInterruptTrip = async (e) => {
    e.preventDefault();
    if (!interruptReason.trim()) return;
    setBusy(true);
    setError(null);
    try {
      stopWatching();
      await tripService.interruptTrip(activeTrip.id, interruptReason.trim());
      setInterruptOpen(false);
      setActiveTrip(null);
      navigate('/driver/history');
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  if (loading) {
    return <SkeletonCard lines={6} />;
  }

  if (!activeTrip) {
    return (
      <div className="bg-white border border-[#E2E8F0] rounded-xl p-10 text-center space-y-4">
        <Navigation className="w-10 h-10 text-[#94A3B8] mx-auto" />
        <h1 className="text-xl font-semibold text-[#0F172A]">No Active Trip</h1>
        <p className="text-sm text-[#64748B]">
          Start a trip from your Driver Dashboard to begin broadcasting live GPS coordinates.
        </p>
        <Link
          to="/driver/dashboard"
          className="inline-flex items-center justify-center px-5 h-11 rounded-lg bg-[#F5A623] text-white text-sm font-semibold"
        >
          Go to Dashboard
        </Link>
      </div>
    );
  }

  const upcomingStops = (activeTrip.stops || []).filter(
    (s) => s.routeProgressMeters >= (activeTrip.routeProgressMeters || 0) - 50
  );

  const mins = Math.floor(elapsedSeconds / 60);
  const secs = elapsedSeconds % 60;
  const hrs = Math.floor(mins / 60);
  const durationLabel = `${hrs > 0 ? `${hrs}h ` : ''}${mins % 60}m ${secs}s`;

  return (
    <div className="space-y-5">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
        <div className="min-w-0">
          <h1 className="text-xl sm:text-2xl font-semibold text-[#0F172A] break-words">
            {activeTrip.busName} ({activeTrip.registrationNumber})
          </h1>
          <div className="flex flex-wrap items-center gap-1.5 mt-2">
            <StatusBadge status={activeTrip.status} />
            <StatusBadge status={activeTrip.trackingStatus} />
            <StatusBadge status={activeTrip.routeDeviationStatus} />
          </div>
          <p className="text-sm text-[#64748B] mt-2 break-words">
            {activeTrip.startName} → {activeTrip.destinationName} • Started {formatTimestamp(activeTrip.startedAt)}
          </p>
        </div>

        <div className="flex flex-col sm:flex-row flex-wrap gap-2.5 shrink-0">
          <button
            type="button"
            onClick={() => setInterruptOpen(true)}
            className="w-full sm:w-auto px-4 min-h-[44px] rounded-lg border border-amber-300 bg-amber-50 hover:bg-amber-100 text-amber-900 text-sm font-semibold inline-flex items-center justify-center gap-2 cursor-pointer"
          >
            <AlertTriangle className="w-4 h-4" />
            Mark Interrupted
          </button>
          <button
            type="button"
            onClick={() => setConfirmStopOpen(true)}
            className="w-full sm:w-auto px-5 min-h-[44px] rounded-lg bg-[#DC2626] hover:bg-red-700 text-white text-sm font-semibold inline-flex items-center justify-center gap-2 cursor-pointer"
          >
            <StopCircle className="w-4 h-4" />
            Stop Trip
          </button>
        </div>
      </div>

      {/* Browser Background GPS Limitation Notice */}
      <div className="bg-amber-50 border border-amber-200 rounded-xl p-3.5 text-xs text-amber-900 flex items-start gap-2.5">
        <AlertTriangle className="w-4 h-4 text-amber-600 shrink-0 mt-0.5" />
        <span>
          <strong>Browser GPS Limitation:</strong> Keep this tracking screen open and unlocked while driving. Mobile
          browsers and OS battery savers suspend background geolocation when the screen is locked or minimized.
        </span>
      </div>

      {(error || gpsError || lastRejection) && (
        <div className="p-3.5 rounded-xl bg-red-50 border border-red-200 text-xs text-[#DC2626]">
          {error || gpsError?.message || `Last telemetry note: ${lastRejection}`}
        </div>
      )}

      {/* Main Split View */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-5 sm:gap-6 items-start">
        <div className="lg:col-span-8 min-w-0">
          <LiveTrackingMap
            routeCoordinates={activeTrip.coordinates}
            busLocation={
              activeTrip.latestLat != null && activeTrip.latestLon != null
                ? { lat: activeTrip.latestLat, lon: activeTrip.latestLon }
                : null
            }
            busLabel={`${activeTrip.busName} (${activeTrip.registrationNumber})`}
            stops={activeTrip.stops}
            approvedPickupPoints={activeTrip.approvedPickupPoints}
            className="h-[50vh] min-h-[280px] sm:h-[420px] lg:h-[560px] w-full"
          />
        </div>

        <div className="lg:col-span-4 space-y-4 min-w-0">
          {/* Telemetry Card */}
          <div className="bg-white border border-[#E2E8F0] rounded-2xl p-4 sm:p-6 space-y-4">
            <h2 className="text-base font-semibold text-[#0F172A]">Live Trip Telemetry</h2>

            <div className="grid grid-cols-2 gap-3 text-sm">
              <div className="bg-[#F8F9FB] p-3 rounded-lg">
                <p className="text-xs text-[#64748B] flex items-center gap-1">
                  <Clock className="w-3.5 h-3.5" /> Duration
                </p>
                <p className="font-semibold text-[#0F172A] mt-0.5">{durationLabel}</p>
              </div>
              <div className="bg-[#F8F9FB] p-3 rounded-lg">
                <p className="text-xs text-[#64748B] flex items-center gap-1">
                  <Gauge className="w-3.5 h-3.5" /> Speed
                </p>
                <p className="font-semibold text-[#0F172A] mt-0.5">{formatSpeed(activeTrip.latestSpeed)}</p>
              </div>
              <div className="bg-[#F8F9FB] p-3 rounded-lg">
                <p className="text-xs text-[#64748B]">GPS Accuracy</p>
                <p className="font-semibold text-[#0F172A] mt-0.5">
                  {activeTrip.latestAccuracy != null ? `~${Math.round(activeTrip.latestAccuracy)} m` : '—'}
                </p>
              </div>
              <div className="bg-[#F8F9FB] p-3 rounded-lg">
                <p className="text-xs text-[#64748B] flex items-center gap-1">
                  <Wifi className="w-3.5 h-3.5" /> Stream
                </p>
                <p className="font-semibold text-[#0F172A] mt-0.5">
                  {isOnline ? (wsConnected ? 'STOMP Live' : 'REST Fallback') : 'Offline'}
                </p>
              </div>
            </div>

            <div className="text-xs text-[#64748B] space-y-1 pt-2 border-t border-[#F1F5F9]">
              <p>
                Route Progress: <strong className="text-[#0F172A]">{formatDistance(activeTrip.routeProgressMeters)}</strong> of{' '}
                {formatDistance(activeTrip.distanceMeters)}
              </p>
              <p>
                Last GPS Update: <strong className="text-[#0F172A]">{formatRelativeTime(activeTrip.lastUpdatedAt)}</strong>
              </p>
            </div>

            <button
              type="button"
              onClick={reload}
              className="w-full h-10 rounded-lg border border-[#CBD5E1] text-xs font-semibold text-[#0F172A] hover:bg-slate-50 cursor-pointer"
            >
              Synchronize Trip Snapshot
            </button>
          </div>

          {/* Upcoming Stops */}
          <div className="bg-white border border-[#E2E8F0] rounded-xl p-5 space-y-3">
            <h2 className="text-base font-semibold text-[#0F172A]">Upcoming Stops</h2>
            {upcomingStops.length === 0 ? (
              <p className="text-xs text-[#64748B]">Approaching final destination: {activeTrip.destinationName}</p>
            ) : (
              <ul className="space-y-2 max-h-56 overflow-y-auto">
                {upcomingStops.map((stop) => (
                  <li key={stop.id} className="flex items-center justify-between text-xs py-1.5 border-b border-[#F1F5F9] last:border-0">
                    <span className="font-medium text-[#0F172A]">
                      {stop.stopOrder}. {stop.stopName}
                    </span>
                    <span className="text-[#64748B]">{formatDistance(stop.routeProgressMeters)}</span>
                  </li>
                ))}
              </ul>
            )}
          </div>
        </div>
      </div>

      <ConfirmModal
        open={confirmStopOpen}
        title="Stop Active Trip?"
        message="This will end your trip, stop GPS broadcasting, and remove your bus from passenger search results."
        confirmLabel="Stop Trip"
        danger
        loading={busy}
        onConfirm={handleStopTrip}
        onCancel={() => setConfirmStopOpen(false)}
      />

      {interruptOpen && (
        <div role="dialog" aria-modal="true" className="fixed inset-0 z-[1100] flex items-center justify-center bg-slate-900/50 p-3 sm:p-4">
          <form
            onSubmit={handleInterruptTrip}
            className="bg-white rounded-2xl border border-[#E2E8F0] shadow-xl w-[calc(100%-1.5rem)] max-w-lg max-h-[90dvh] overflow-y-auto p-4 sm:p-6 space-y-4"
          >
            <h3 className="text-lg font-semibold text-[#0F172A]">Mark Trip Interrupted</h3>
            <p className="text-xs text-[#64748B]">
              Passengers tracking this bus will be notified immediately.
            </p>
            <div>
              <label htmlFor="interruptReason" className="block text-sm font-medium text-[#0F172A] mb-1.5">
                Interruption Reason
              </label>
              <textarea
                id="interruptReason"
                rows={3}
                required
                placeholder="e.g., Mechanical breakdown near Dewas bypass"
                value={interruptReason}
                onChange={(e) => setInterruptReason(e.target.value)}
                className="w-full p-3 rounded-lg border border-[#CBD5E1] text-sm focus:border-[#F5A623] focus:outline-none"
              />
            </div>
            <div className="flex flex-col-reverse sm:flex-row sm:justify-end gap-2.5 sm:gap-3">
              <button
                type="button"
                onClick={() => setInterruptOpen(false)}
                className="w-full sm:w-auto px-4 min-h-[44px] rounded-lg border border-[#CBD5E1] text-sm font-semibold cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="submit"
                disabled={busy}
                className="w-full sm:w-auto px-4 min-h-[44px] rounded-lg bg-[#DC2626] text-white text-sm font-semibold cursor-pointer"
              >
                {busy ? 'Submitting...' : 'Confirm Interruption'}
              </button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
}
