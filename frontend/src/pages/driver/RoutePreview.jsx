import { CheckCircle2, Edit3, Loader2 } from 'lucide-react';
import { useEffect, useState } from 'react';
import { Navigate, useLocation, useNavigate } from 'react-router-dom';
import { RouteMap } from '../../components/maps/RouteMap';
import { extractErrorMessage } from '../../services/api';
import { routeService } from '../../services/routeService';
import { formatDistance, formatDuration, formatPickupPolicy } from '../../utils/formatters';

export function RoutePreview() {
  const location = useLocation();
  const navigate = useNavigate();
  const draft = location.state?.draft;
  const preview = location.state?.preview;

  const [selectedIdx, setSelectedIdx] = useState(0);
  const [saving, setSaving] = useState(false);
  const [wakingServer, setWakingServer] = useState(false);
  const [error, setError] = useState(null);

  useEffect(() => {
    if (!saving) return undefined;
    const timer = setTimeout(() => setWakingServer(true), 5000);
    return () => clearTimeout(timer);
  }, [saving]);

  if (!draft || !preview || !preview.routeOptions?.length) {
    return <Navigate to="/driver/routes/new" replace />;
  }

  const options = preview.routeOptions;
  const selectedOption = options[selectedIdx] || options[0];

  const handleConfirmAndSave = async () => {
    if (saving) return;
    setSaving(true);
    setError(null);
    try {
      await routeService.createRoute({
        ...draft,
        selectedOptionIndex: selectedIdx,
        confirmed: true,
        routeCoordinates: selectedOption.coordinates,
        distanceMeters: selectedOption.distanceMeters,
        estimatedDurationSeconds: selectedOption.estimatedDurationSeconds,
      });
      navigate('/driver/routes');
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setSaving(false);
      setWakingServer(false);
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-semibold text-[#0F172A]">Preview &amp; Confirm Route</h1>
          <p className="text-sm text-[#64748B]">
            Verify the road geometry, intermediate stops, and pickup policy before starting trips.
          </p>
        </div>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-5 sm:gap-6 items-start">
        <div className="lg:col-span-8 bg-white border border-[#E2E8F0] rounded-2xl p-3 sm:p-5 min-w-0">
          <RouteMap
            coordinates={selectedOption.coordinates}
            alternativeRoutes={options}
            selectedOptionIndex={selectedIdx}
            start={draft.start}
            destination={draft.destination}
            stops={preview.previewStops || draft.stops}
            approvedPickupPoints={draft.approvedPickupPoints}
            className="h-[50vh] min-h-[280px] sm:h-[420px] lg:h-[460px] w-full"
          />
        </div>

        <div className="lg:col-span-4 bg-white border border-[#E2E8F0] rounded-2xl p-4 sm:p-6 space-y-5 min-w-0">
          <div>
            <p className="text-xs text-[#64748B]">Route</p>
            <h2 className="text-base font-semibold text-[#0F172A] break-words">
              {draft.startName} → {draft.destinationName}
            </h2>
          </div>

          {options.length > 1 && (
            <div className="space-y-2">
              <p className="text-xs font-semibold text-[#0F172A]">Available Road Routes</p>
              <div className="space-y-2">
                {options.map((opt, idx) => (
                  <button
                    key={idx}
                    type="button"
                    onClick={() => setSelectedIdx(idx)}
                    className={`w-full text-left p-3 rounded-lg border text-xs cursor-pointer ${
                      idx === selectedIdx
                        ? 'border-[#F5A623] bg-amber-50 text-[#0F172A]'
                        : 'border-[#E2E8F0] hover:bg-slate-50'
                    }`}
                  >
                    <p className="font-semibold">
                      Route {idx + 1} • {formatDistance(opt.distanceMeters)}
                    </p>
                    <p className="text-[#64748B]">Est. {formatDuration(opt.estimatedDurationSeconds)}</p>
                  </button>
                ))}
              </div>
            </div>
          )}

          <div className="grid grid-cols-2 gap-3 bg-[#F8F9FB] rounded-lg p-3.5 text-sm">
            <div>
              <p className="text-xs text-[#64748B]">Total Distance</p>
              <p className="font-semibold text-[#0F172A]">{formatDistance(selectedOption.distanceMeters)}</p>
            </div>
            <div>
              <p className="text-xs text-[#64748B]">Est. Duration</p>
              <p className="font-semibold text-[#0F172A]">{formatDuration(selectedOption.estimatedDurationSeconds)}</p>
            </div>
          </div>

          <div className="text-xs space-y-1">
            <p className="text-[#64748B]">Pickup Policy</p>
            <p className="font-semibold text-[#0F172A]">{formatPickupPolicy(draft.pickupPolicy)}</p>
          </div>

          {draft.stops?.length > 0 && (
            <div className="space-y-1.5">
              <p className="text-xs text-[#64748B]">Intermediate Stops ({draft.stops.length})</p>
              <ul className="text-xs text-[#0F172A] space-y-1 max-h-40 overflow-y-auto">
                {draft.stops.map((s, idx) => (
                  <li key={idx}>
                    {idx + 1}. {s.stopName}
                  </li>
                ))}
              </ul>
            </div>
          )}

          {error && <div className="p-3 rounded-lg bg-red-50 border border-red-200 text-xs text-[#DC2626]">{error}</div>}

          <div className="space-y-2.5 pt-2">
            <button
              type="button"
              disabled={saving}
              onClick={handleConfirmAndSave}
              className="w-full h-11 rounded-lg bg-[#F5A623] hover:bg-[#E09416] text-white text-sm font-semibold inline-flex items-center justify-center gap-2 disabled:opacity-60 cursor-pointer"
            >
              {saving ? <Loader2 className="w-4 h-4 animate-spin" /> : <CheckCircle2 className="w-4 h-4" />}
              {saving ? (wakingServer ? 'Waking up server, please wait...' : 'Confirming Route...') : 'Confirm Route'}
            </button>
            <button
              type="button"
              disabled={saving}
              onClick={() => navigate('/driver/routes/new', { state: { draft } })}
              className="w-full h-11 rounded-lg border border-[#CBD5E1] text-sm font-semibold text-[#0F172A] hover:bg-slate-50 inline-flex items-center justify-center gap-2 disabled:opacity-50 cursor-pointer"
            >
              <Edit3 className="w-4 h-4" />
              Edit Route
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}
