import { AlertTriangle, CheckCircle2, MapPin, Navigation } from 'lucide-react';
import { useState } from 'react';
import { useGeolocation } from '../../hooks/useGeolocation';

export function LocationPermissionCard({ requireForDriver = false, onLocationReady }) {
  const { permissionState, position, gpsError, requestCurrentLocation, isGpsUsable } = useGeolocation();
  const [requesting, setRequesting] = useState(false);

  const handleRequest = async () => {
    setRequesting(true);
    try {
      const coords = await requestCurrentLocation();
      if (onLocationReady) onLocationReady(coords);
    } catch {
      // handled in context
    } finally {
      setRequesting(false);
    }
  };

  if (permissionState === 'granted' && isGpsUsable && position) {
    return (
      <div className="bg-emerald-50 border border-emerald-200 rounded-2xl p-4 sm:p-5 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
        <div className="flex items-start sm:items-center gap-3 min-w-0">
          <CheckCircle2 className="w-5 h-5 text-[#16A34A] shrink-0 mt-0.5 sm:mt-0" />
          <div className="min-w-0">
            <p className="text-sm font-semibold text-[#0F172A]">GPS Location Active</p>
            <p className="text-xs text-[#64748B] break-all sm:break-normal">
              Accuracy: ~{Math.round(position.accuracy || 0)} m ({position.lat.toFixed(5)}, {position.lon.toFixed(5)})
            </p>
          </div>
        </div>
        <button
          type="button"
          onClick={handleRequest}
          disabled={requesting}
          className="w-full sm:w-auto min-h-[44px] sm:min-h-0 px-3.5 py-2 text-xs font-semibold rounded-lg bg-white border border-emerald-300 text-emerald-800 hover:bg-emerald-100 cursor-pointer shrink-0"
        >
          {requesting ? 'Refreshing...' : 'Refresh GPS'}
        </button>
      </div>
    );
  }

  return (
    <div className="bg-white border border-[#E2E8F0] rounded-2xl p-4 sm:p-5 space-y-3">
      <div className="flex flex-col sm:flex-row sm:items-start sm:justify-between gap-3">
        <div className="flex items-start gap-3 min-w-0">
          <div className="p-2 rounded-lg bg-amber-50 text-[#D97706] shrink-0">
            <MapPin className="w-5 h-5" />
          </div>
          <div className="min-w-0">
            <h3 className="text-sm font-semibold text-[#0F172A]">
              {requireForDriver ? 'Driver GPS Permission Required' : 'Enable Location Access'}
            </h3>
            <p className="text-xs text-[#64748B] mt-0.5">
              {requireForDriver
                ? 'Usable GPS access is required before you can start sharing live bus coordinates.'
                : 'Allow GPS access to quickly detect your pickup point, or enter locations manually.'}
            </p>
          </div>
        </div>
        <button
          type="button"
          onClick={handleRequest}
          disabled={requesting}
          className="w-full sm:w-auto inline-flex items-center justify-center gap-2 px-4 min-h-[44px] rounded-lg bg-[#F5A623] hover:bg-[#E09416] text-white text-sm font-semibold disabled:opacity-60 cursor-pointer shrink-0"
        >
          <Navigation className="w-4 h-4" />
          {requesting ? 'Detecting...' : 'Enable Location'}
        </button>
      </div>

      {gpsError && (
        <div className="bg-amber-50 border border-amber-200 rounded-lg p-3 text-xs text-amber-900 space-y-1.5">
          <div className="flex items-center gap-1.5 font-semibold">
            <AlertTriangle className="w-4 h-4 text-amber-600 shrink-0" />
            <span>{gpsError.message}</span>
          </div>
          {permissionState === 'denied' && (
            <p className="text-amber-800">
              To enable location: click the lock/site-info icon next to the browser address bar → Site Settings → set{' '}
              <strong>Location</strong> to <strong>Allow</strong>, then click &quot;Enable Location&quot; again.
            </p>
          )}
        </div>
      )}
    </div>
  );
}
