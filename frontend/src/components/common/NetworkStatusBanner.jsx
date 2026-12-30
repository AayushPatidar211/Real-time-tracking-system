import { RefreshCw, WifiOff } from 'lucide-react';
import { useEffect, useState } from 'react';
import { useLocation } from 'react-router-dom';
import { useGeolocation } from '../../hooks/useGeolocation';
import { useWebSocket } from '../../hooks/useWebSocket';

const LIVE_TELEMETRY_PATHS = [
  '/driver/active-trip',
  '/passenger/live-tracking',
  '/passenger/available-buses',
  '/passenger/trip-progress',
];

export function NetworkStatusBanner() {
  const { isOnline } = useGeolocation();
  const { connected, reconnect } = useWebSocket();
  const location = useLocation();
  const [handshakeGraceElapsed, setHandshakeGraceElapsed] = useState(false);

  const needsLiveTelemetry = LIVE_TELEMETRY_PATHS.some((p) => location.pathname.startsWith(p));

  useEffect(() => {
    if (connected) {
      return undefined;
    }
    const timer = setTimeout(() => {
      setHandshakeGraceElapsed(true);
    }, 3500);
    return () => clearTimeout(timer);
  }, [connected]);

  if (!isOnline) {
    return (
      <div
        role="status"
        aria-live="polite"
        className="px-4 py-2.5 text-sm flex flex-wrap items-center justify-between gap-2 border-b bg-red-50 border-red-200 text-[#DC2626]"
      >
        <div className="flex items-center gap-2 font-medium">
          <WifiOff className="w-4 h-4 shrink-0" />
          <span>You are offline. Live GPS sharing and real-time updates will resume when internet returns.</span>
        </div>
      </div>
    );
  }

  if (connected || !needsLiveTelemetry || !handshakeGraceElapsed) {
    return null;
  }

  return (
    <div
      role="status"
      aria-live="polite"
      className="px-4 py-2.5 text-sm flex flex-wrap items-center justify-between gap-2 border-b bg-amber-50 border-amber-200 text-amber-800"
    >
      <div className="flex items-center gap-2 font-medium">
        <WifiOff className="w-4 h-4 shrink-0" />
        <span>Real-time WebSocket stream is reconnecting...</span>
      </div>
      <button
        type="button"
        onClick={reconnect}
        className="inline-flex items-center gap-1.5 px-3 py-1 rounded-md bg-white border border-amber-300 text-amber-900 text-xs font-semibold hover:bg-amber-100 cursor-pointer"
      >
        <RefreshCw className="w-3.5 h-3.5" />
        Reconnect now
      </button>
    </div>
  );
}
