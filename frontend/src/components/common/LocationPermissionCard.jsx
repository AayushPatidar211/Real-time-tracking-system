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
      <div className="bg-emerald-50 border border-emerald-200 rounded-xl p-4 flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-3">
          <CheckCircle2 className="w-5 h-5 text-[#16A34A] shrink-0" />
          <div>
            <p className="text-sm font-semibold text-[#0F172A]">GPS Location Active</p>
            <p className="text-xs text-[#64748B]">
              Accuracy: ~{Math.round(position.accuracy || 0)} m ({position.lat.toFixed(5)}, {position.lon.toFixed(5)})
            </p>
          </div>
        </div>
        <button
          type="button"
          onClick={handleRequest}
          disabled={requesting}
          className="px-3 py-2 text-xs font-semibold rounded-lg bg-white border border-emerald-300 text-emerald-800 hover:bg-emerald-100 cursor-pointer"
        >
          {requesting ? 'Refreshing...' : 'Refresh GPS'}
        </button>
      </div>
    );
  }

  return (
    <div className="bg-white border border-[#E2E8F0] rounded-xl p-4 space-y-3">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="flex items-start gap-3">
          <div className="p-2 rounded-lg bg-[#EAF2FF] text-[#1677FF] shrink-0">
            <MapPin className="w-5 h-5" />
          </div>
          <div>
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
          className="inline-flex items-center gap-2 px-4 h-10 rounded-lg bg-[#1677FF] hover:bg-[#0958D9] text-white text-sm font-semibold disabled:opacity-60 cursor-pointer"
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
