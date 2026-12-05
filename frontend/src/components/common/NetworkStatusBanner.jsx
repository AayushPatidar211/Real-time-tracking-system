import { WifiOff, RefreshCw } from 'lucide-react';
import { useGeolocation } from '../../hooks/useGeolocation';
import { useWebSocket } from '../../hooks/useWebSocket';

export function NetworkStatusBanner() {
  const { isOnline } = useGeolocation();
  const { connected, reconnect } = useWebSocket();

  if (isOnline && connected) return null;

  return (
    <div
      role="status"
      aria-live="polite"
      className={`px-4 py-2.5 text-sm flex flex-wrap items-center justify-between gap-2 border-b ${
        !isOnline
          ? 'bg-red-50 border-red-200 text-[#DC2626]'
          : 'bg-amber-50 border-amber-200 text-amber-800'
      }`}
    >
      <div className="flex items-center gap-2 font-medium">
        <WifiOff className="w-4 h-4 shrink-0" />
        {!isOnline ? (
          <span>You are offline. Live GPS sharing and real-time updates will resume when internet returns.</span>
        ) : (
          <span>Real-time WebSocket stream is reconnecting...</span>
        )}
      </div>
      {isOnline && !connected && (
        <button
          type="button"
          onClick={reconnect}
          className="inline-flex items-center gap-1.5 px-3 py-1 rounded-md bg-white border border-amber-300 text-amber-900 text-xs font-semibold hover:bg-amber-100 cursor-pointer"
        >
          <RefreshCw className="w-3.5 h-3.5" />
          Reconnect now
        </button>
      )}
    </div>
  );
}
