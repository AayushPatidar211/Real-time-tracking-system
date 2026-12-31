import { ArrowDown, ArrowUp, CheckCircle2, Loader2, Map as MapIcon, Plus, Trash2 } from 'lucide-react';
import { useCallback, useEffect, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { ConfirmModal } from '../../components/common/ConfirmModal';
import { LocationAutocompleteInput } from '../../components/common/LocationAutocompleteInput';
import { SkeletonCard } from '../../components/common/SkeletonCard';
import { StatusBadge } from '../../components/common/StatusBadge';
import { LocationPicker } from '../../components/maps/LocationPicker';
import { RouteMap } from '../../components/maps/RouteMap';
import { extractErrorMessage } from '../../services/api';
import { routeService } from '../../services/routeService';
import { formatDistance, formatDuration, formatPickupPolicy } from '../../utils/formatters';

export function MyRoutes() {
  const [routes, setRoutes] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [deleteTarget, setDeleteTarget] = useState(null);
  const [busy, setBusy] = useState(false);
  const [confirmingId, setConfirmingId] = useState(null);
  const [wakingServer, setWakingServer] = useState(false);

  useEffect(() => {
    if (!busy) return undefined;
    const timer = setTimeout(() => setWakingServer(true), 5000);
    return () => clearTimeout(timer);
  }, [busy]);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const list = await routeService.getMyRoutes();
      setRoutes(list || []);
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  const handleConfirm = async (routeId) => {
    if (busy) return;
    setBusy(true);
    setConfirmingId(routeId);
    setError(null);
    try {
      await routeService.confirmRoute(routeId);
      await load();
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setBusy(false);
      setConfirmingId(null);
      setWakingServer(false);
    }
  };

  const handleDelete = async () => {
    if (!deleteTarget || busy) return;
    const deletedId = deleteTarget.id;
    setBusy(true);
    setError(null);
    try {
      await routeService.deleteRoute(deletedId);
      setRoutes((prev) => prev.filter((r) => r.id !== deletedId));
      setDeleteTarget(null);
      await load();
    } catch (err) {
      setError(extractErrorMessage(err));
      setDeleteTarget(null);
    } finally {
      setBusy(false);
      setWakingServer(false);
    }
  };

  return (
    <div className="space-y-5 sm:space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
        <div className="min-w-0">
          <h1 className="text-xl sm:text-2xl font-semibold text-[#0F172A]">My Routes</h1>
          <p className="text-sm text-[#64748B]">Manage road-matched routes, intermediate stops, and pickup policies.</p>
        </div>
        <Link
          to="/driver/routes/new"
          className="w-full sm:w-auto inline-flex items-center justify-center gap-2 px-4 min-h-[44px] rounded-lg bg-[#F5A623] hover:bg-[#E09416] text-white text-sm font-semibold shrink-0"
        >
          <Plus className="w-4 h-4" />
          Create Route
        </Link>
      </div>

      {error && <div className="p-3.5 rounded-xl bg-red-50 border border-red-200 text-sm text-[#DC2626]">{error}</div>}

      {loading ? (
        <SkeletonCard lines={4} />
      ) : routes.length === 0 ? (
        <div className="bg-white border border-[#E2E8F0] rounded-xl p-10 text-center space-y-3">
          <MapIcon className="w-10 h-10 text-[#94A3B8] mx-auto" />
          <h2 className="text-lg font-semibold text-[#0F172A]">No Routes Created</h2>
          <p className="text-sm text-[#64748B]">Create a route with real road geometry, intermediate stops, and pickup rules.</p>
          <Link
            to="/driver/routes/new"
            className="inline-flex items-center gap-2 px-5 h-11 rounded-lg bg-[#F5A623] text-white text-sm font-semibold"
          >
            <Plus className="w-4 h-4" />
            Create Route
          </Link>
        </div>
      ) : (
        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
          {routes.map((route) => (
            <div key={route.id} className="bg-white border border-[#E2E8F0] rounded-2xl p-4 sm:p-6 space-y-3 min-w-0">
              <div className="flex items-start justify-between gap-3">
                <div className="min-w-0">
                  <h3 className="text-base font-semibold text-[#0F172A] break-words">{route.routeName}</h3>
                  <p className="text-xs text-[#64748B] mt-0.5 break-words">
                    {route.startName} → {route.destinationName}
                  </p>
                </div>
                <StatusBadge
                  status={route.confirmed ? 'ACKNOWLEDGED' : 'PENDING'}
                  label={route.confirmed ? `Confirmed v${route.routeVersion}` : 'Draft'}
                />
              </div>

              <div className="grid grid-cols-3 gap-2 text-xs bg-[#F8F9FB] rounded-lg p-3">
                <div>
                  <p className="text-[#64748B]">Distance</p>
                  <p className="font-semibold text-[#0F172A]">{formatDistance(route.distanceMeters)}</p>
                </div>
                <div>
                  <p className="text-[#64748B]">Est. Duration</p>
                  <p className="font-semibold text-[#0F172A]">{formatDuration(route.estimatedDurationSeconds)}</p>
                </div>
                <div>
                  <p className="text-[#64748B]">Stops</p>
                  <p className="font-semibold text-[#0F172A]">{route.stops?.length || 0}</p>
                </div>
              </div>

              <p className="text-xs text-[#64748B]">Policy: {formatPickupPolicy(route.pickupPolicy)}</p>

              <div className="flex flex-col sm:flex-row items-stretch sm:items-center gap-2 pt-2 border-t border-[#F1F5F9]">
                {!route.confirmed && (
                  <button
                    type="button"
                    disabled={busy}
                    onClick={() => handleConfirm(route.id)}
                    className="sm:flex-1 min-h-[44px] sm:min-h-0 sm:h-10 rounded-lg bg-[#F5A623] hover:bg-[#E09416] text-white text-xs font-semibold inline-flex items-center justify-center gap-1.5 disabled:opacity-60 cursor-pointer"
                  >
                    {confirmingId === route.id ? (
                      <Loader2 className="w-3.5 h-3.5 animate-spin" />
                    ) : (
                      <CheckCircle2 className="w-3.5 h-3.5" />
                    )}
                    {confirmingId === route.id
                      ? wakingServer
                        ? 'Waking up server...'
                        : 'Confirming...'
                      : 'Confirm Route'}
                  </button>
                )}
                <button
                  type="button"
                  disabled={busy}
                  onClick={() => setDeleteTarget(route)}
                  className="px-4 min-h-[44px] sm:min-h-0 sm:h-10 rounded-lg border border-red-200 text-xs font-semibold text-[#DC2626] hover:bg-red-50 inline-flex items-center justify-center gap-1.5 disabled:opacity-50 cursor-pointer"
                >
                  <Trash2 className="w-3.5 h-3.5" />
                  Delete
                </button>
              </div>
            </div>
          ))}
        </div>
      )}

      <ConfirmModal
        open={Boolean(deleteTarget)}
        title="Delete Route"
        message={`Delete route "${deleteTarget?.routeName}"? Past trip history and passenger tracking records will remain preserved.`}
        confirmLabel="Delete Route"
        danger
        loading={busy}
        onConfirm={handleDelete}
        onCancel={() => setDeleteTarget(null)}
      />
    </div>
  );
}

export function CreateRoute() {
  const location = useLocation();
  const navigate = useNavigate();
  const initialDraft = location.state?.draft;

  const [routeName, setRouteName] = useState(initialDraft?.routeName || '');
  const [start, setStart] = useState(initialDraft?.start || null);
  const [destination, setDestination] = useState(initialDraft?.destination || null);
  const [stops, setStops] = useState(initialDraft?.stops || []);
  const [approvedPickups, setApprovedPickups] = useState(initialDraft?.approvedPickupPoints || []);
  const [pickupPolicy, setPickupPolicy] = useState(initialDraft?.pickupPolicy || 'BOTH');
  const [pickerTarget, setPickerTarget] = useState(null); // 'start' | 'destination' | 'stop' | 'approved'
  const [pendingStop, setPendingStop] = useState(null);
  const [pendingApproved, setPendingApproved] = useState(null);
  const [previewing, setPreviewing] = useState(false);
  const [wakingServer, setWakingServer] = useState(false);
  const [error, setError] = useState(null);

  useEffect(() => {
    if (!previewing) return undefined;
    const timer = setTimeout(() => setWakingServer(true), 5000);
    return () => clearTimeout(timer);
  }, [previewing]);

  const handleAddStop = () => {
    if (!pendingStop) return;
    setStops((prev) => [
      ...prev,
      {
        stopName: pendingStop.name,
        lat: pendingStop.lat,
        lon: pendingStop.lon,
        pickupAllowed: true,
        dropoffAllowed: true,
        estimatedStopDurationSeconds: 60,
      },
    ]);
    setPendingStop(null);
  };

  const handleAddApprovedPickup = () => {
    if (!pendingApproved) return;
    setApprovedPickups((prev) => [
      ...prev,
      {
        locationName: pendingApproved.name,
        lat: pendingApproved.lat,
        lon: pendingApproved.lon,
        pickupAllowed: true,
        dropoffAllowed: false,
        approvalStatus: 'APPROVED',
      },
    ]);
    setPendingApproved(null);
  };

  const moveStop = (index, dir) => {
    const target = index + dir;
    if (target < 0 || target >= stops.length) return;
    const copy = [...stops];
    const [item] = copy.splice(index, 1);
    copy.splice(target, 0, item);
    setStops(copy);
  };

  const isValidCoord = (pt) => {
    if (!pt || pt.lat === null || pt.lat === undefined || pt.lon === null || pt.lon === undefined) return false;
    const lat = Number(pt.lat);
    const lon = Number(pt.lon);
    return Number.isFinite(lat) && Number.isFinite(lon) && lat >= -90 && lat <= 90 && lon >= -180 && lon <= 180;
  };

  const handlePreview = async (e) => {
    e.preventDefault();
    setError(null);
    if (!isValidCoord(start) || !isValidCoord(destination)) {
      setError('Please select valid origin and destination coordinates from search suggestions or the map.');
      return;
    }
    if (
      stops.length === 0 &&
      Math.abs(Number(start.lat) - Number(destination.lat)) < 0.0001 &&
      Math.abs(Number(start.lon) - Number(destination.lon)) < 0.0001
    ) {
      setError('Starting location and destination cannot be the same location.');
      return;
    }

    setPreviewing(true);
    try {
      const preview = await routeService.previewRoute({
        start,
        destination,
        stops,
        pickupPolicy,
        alternatives: stops.length === 0,
      });

      navigate('/driver/routes/preview', {
        state: {
          draft: {
            routeName,
            startName: start.name,
            start,
            destinationName: destination.name,
            destination,
            stops,
            approvedPickupPoints: approvedPickups,
            pickupPolicy,
          },
          preview,
        },
      });
    } catch (err) {
      setError(extractErrorMessage(err, 'Unable to calculate road route. Please check locations and retry.'));
    } finally {
      setPreviewing(false);
      setWakingServer(false);
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold text-[#0F172A]">Create Route</h1>
        <p className="text-sm text-[#64748B]">
          Build an actual road route using Geoapify, configure intermediate bus stops, and set your pickup policy.
        </p>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-5 sm:gap-6 items-start">
        <form onSubmit={handlePreview} className="lg:col-span-6 bg-white border border-[#E2E8F0] rounded-2xl p-4 sm:p-6 space-y-5 min-w-0">
          <div>
            <label htmlFor="routeName" className="block text-sm font-medium text-[#0F172A] mb-1.5">
              Route Title (Optional)
            </label>
            <input
              id="routeName"
              type="text"
              placeholder="e.g., Indore – Dewas – Ujjain Express"
              value={routeName}
              onChange={(e) => setRouteName(e.target.value)}
              className="w-full h-11 px-3.5 rounded-lg border border-[#CBD5E1] text-sm focus:border-[#F5A623] focus:outline-none"
            />
          </div>

          <div className="space-y-1.5">
            <LocationAutocompleteInput
              id="startLocation"
              label="Starting Location"
              required
              value={start}
              onSelect={setStart}
            />
            <button
              type="button"
              onClick={() => setPickerTarget(pickerTarget === 'start' ? null : 'start')}
              className="text-xs font-semibold text-[#D97706] hover:underline cursor-pointer"
            >
              {pickerTarget === 'start' ? 'Close map picker' : 'Or pick starting location on map'}
            </button>
          </div>

          <div className="space-y-1.5">
            <LocationAutocompleteInput
              id="destLocation"
              label="Final Destination"
              required
              value={destination}
              onSelect={setDestination}
            />
            <button
              type="button"
              onClick={() => setPickerTarget(pickerTarget === 'destination' ? null : 'destination')}
              className="text-xs font-semibold text-[#D97706] hover:underline cursor-pointer"
            >
              {pickerTarget === 'destination' ? 'Close map picker' : 'Or pick destination on map'}
            </button>
          </div>

          {/* Intermediate Stops */}
          <div className="border-t border-[#E2E8F0] pt-4 space-y-3">
            <label className="block text-sm font-medium text-[#0F172A]">Intermediate Towns &amp; Bus Stops</label>
            <div className="flex flex-col sm:flex-row gap-2 sm:items-end">
              <div className="flex-1 min-w-0">
                <LocationAutocompleteInput
                  id="stopInput"
                  placeholder="Add intermediate stop or town..."
                  value={pendingStop}
                  onSelect={setPendingStop}
                />
              </div>
              <button
                type="button"
                onClick={handleAddStop}
                disabled={!pendingStop}
                className="w-full sm:w-auto min-h-[44px] h-11 px-4 rounded-lg bg-amber-50 text-[#D97706] text-sm font-semibold hover:bg-amber-100 disabled:opacity-50 cursor-pointer shrink-0"
              >
                Add Stop
              </button>
            </div>

            {stops.length > 0 && (
              <div className="space-y-2">
                {stops.map((stop, idx) => (
                  <div key={`${stop.stopName}-${idx}`} className="bg-[#F8F9FB] border border-[#E2E8F0] rounded-lg p-3 space-y-2">
                    <div className="flex items-center justify-between gap-2">
                      <span className="text-sm font-medium text-[#0F172A]">
                        {idx + 1}. {stop.stopName}
                      </span>
                      <div className="flex items-center gap-1">
                        <button
                          type="button"
                          onClick={() => moveStop(idx, -1)}
                          disabled={idx === 0}
                          aria-label="Move stop up"
                          className="p-1.5 rounded hover:bg-white disabled:opacity-40 cursor-pointer"
                        >
                          <ArrowUp className="w-4 h-4" />
                        </button>
                        <button
                          type="button"
                          onClick={() => moveStop(idx, 1)}
                          disabled={idx === stops.length - 1}
                          aria-label="Move stop down"
                          className="p-1.5 rounded hover:bg-white disabled:opacity-40 cursor-pointer"
                        >
                          <ArrowDown className="w-4 h-4" />
                        </button>
                        <button
                          type="button"
                          onClick={() => setStops((prev) => prev.filter((_, i) => i !== idx))}
                          aria-label="Remove stop"
                          className="p-1.5 rounded text-[#DC2626] hover:bg-red-50 cursor-pointer"
                        >
                          <Trash2 className="w-4 h-4" />
                        </button>
                      </div>
                    </div>
                    <div className="flex flex-wrap gap-4 text-xs text-[#64748B]">
                      <label className="inline-flex items-center gap-1.5 cursor-pointer">
                        <input
                          type="checkbox"
                          checked={stop.pickupAllowed}
                          onChange={(e) =>
                            setStops((prev) =>
                              prev.map((s, i) => (i === idx ? { ...s, pickupAllowed: e.target.checked } : s))
                            )
                          }
                        />
                        Pickup allowed
                      </label>
                      <label className="inline-flex items-center gap-1.5 cursor-pointer">
                        <input
                          type="checkbox"
                          checked={stop.dropoffAllowed}
                          onChange={(e) =>
                            setStops((prev) =>
                              prev.map((s, i) => (i === idx ? { ...s, dropoffAllowed: e.target.checked } : s))
                            )
                          }
                        />
                        Drop-off allowed
                      </label>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>

          {/* Pickup Policy */}
          <div className="border-t border-[#E2E8F0] pt-4 space-y-2">
            <label htmlFor="pickupPolicy" className="block text-sm font-medium text-[#0F172A]">
              Pickup Policy
            </label>
            <select
              id="pickupPolicy"
              value={pickupPolicy}
              onChange={(e) => setPickupPolicy(e.target.value)}
              className="w-full h-11 px-3 rounded-lg border border-[#CBD5E1] text-sm bg-white focus:border-[#F5A623] focus:outline-none"
            >
              <option value="FIXED_STOPS">Fixed Stops Only</option>
              <option value="FLEXIBLE_PICKUP">Flexible Pickup (Approved Points / Zones)</option>
              <option value="BOTH">Both (Fixed Stops &amp; Flexible Pickup)</option>
            </select>
          </div>

          {(pickupPolicy === 'FLEXIBLE_PICKUP' || pickupPolicy === 'BOTH') && (
            <div className="space-y-3 bg-[#F8F9FB] rounded-xl p-4 border border-[#E2E8F0]">
              <label className="block text-sm font-medium text-[#0F172A]">
                Approved Roadside Pickup Points (Optional)
              </label>
              <div className="flex flex-col sm:flex-row gap-2 sm:items-end">
                <div className="flex-1 min-w-0">
                  <LocationAutocompleteInput
                    id="approvedPickupInput"
                    placeholder="Add safe roadside boarding point..."
                    value={pendingApproved}
                    onSelect={setPendingApproved}
                  />
                </div>
                <button
                  type="button"
                  onClick={handleAddApprovedPickup}
                  disabled={!pendingApproved}
                  className="w-full sm:w-auto min-h-[44px] h-11 px-4 rounded-lg bg-amber-100 text-amber-900 text-xs font-semibold hover:bg-amber-200 disabled:opacity-50 cursor-pointer shrink-0"
                >
                  Add Point
                </button>
              </div>
              {approvedPickups.map((pt, idx) => (
                <div key={idx} className="flex items-center justify-between text-xs bg-white px-3 py-2 rounded-lg border border-[#E2E8F0]">
                  <span>{pt.locationName}</span>
                  <button
                    type="button"
                    onClick={() => setApprovedPickups((prev) => prev.filter((_, i) => i !== idx))}
                    className="text-[#DC2626] font-semibold cursor-pointer"
                  >
                    Remove
                  </button>
                </div>
              ))}
            </div>
          )}

          {error && <div className="p-3 rounded-lg bg-red-50 border border-red-200 text-xs text-[#DC2626]">{error}</div>}

          <button
            type="submit"
            disabled={previewing}
            className="w-full h-11 rounded-lg bg-[#F5A623] hover:bg-[#E09416] text-white text-sm font-semibold inline-flex items-center justify-center gap-2 disabled:opacity-60 cursor-pointer"
          >
            {previewing && <Loader2 className="w-4 h-4 animate-spin" />}
            {previewing
              ? wakingServer
                ? 'Waking up server, please wait...'
                : 'Calculating Road Route...'
              : 'Preview Route'}
          </button>
        </form>

        {/* Right Side Map */}
        <div className="lg:col-span-6 space-y-4 min-w-0">
          {pickerTarget ? (
            <div className="bg-white border border-[#F5A623] rounded-2xl p-4 sm:p-5 space-y-3">
              <div className="flex items-center justify-between gap-2">
                <p className="text-sm font-semibold text-[#0F172A]">
                  Click map to set {pickerTarget === 'start' ? 'Starting Location' : 'Final Destination'}
                </p>
                <button
                  type="button"
                  onClick={() => setPickerTarget(null)}
                  className="text-xs font-semibold text-[#64748B] hover:text-[#0F172A] cursor-pointer shrink-0"
                >
                  Done
                </button>
              </div>
              <LocationPicker
                selected={pickerTarget === 'start' ? start : destination}
                onPick={(picked) => {
                  if (pickerTarget === 'start') setStart(picked);
                  if (pickerTarget === 'destination') setDestination(picked);
                }}
                className="h-[50vh] min-h-[280px] sm:h-[420px] w-full"
              />
            </div>
          ) : (
            <div className="bg-white border border-[#E2E8F0] rounded-2xl p-4 sm:p-5 space-y-2">
              <p className="text-sm font-semibold text-[#0F172A]">Route Waypoints Map</p>
              <RouteMap
                start={start}
                destination={destination}
                stops={stops}
                approvedPickupPoints={approvedPickups}
                className="h-[50vh] min-h-[280px] sm:h-[440px] w-full"
              />
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
