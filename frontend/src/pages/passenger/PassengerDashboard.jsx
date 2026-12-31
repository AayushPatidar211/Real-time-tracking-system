import { ArrowRight, Crosshair, MapPin, Navigation, Search } from 'lucide-react';
import { useCallback, useEffect, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { LocationAutocompleteInput } from '../../components/common/LocationAutocompleteInput';
import { LocationPermissionCard } from '../../components/common/LocationPermissionCard';
import { StatusBadge } from '../../components/common/StatusBadge';
import { LocationPicker } from '../../components/maps/LocationPicker';
import { useAuth } from '../../hooks/useAuth';
import { useGeolocation } from '../../hooks/useGeolocation';
import { locationApiService, passengerService } from '../../services/passengerService';
import { formatTimestamp } from '../../utils/formatters';

export function PassengerDashboard() {
  const { user, isAuthenticated } = useAuth();
  const location = useLocation();
  const navigate = useNavigate();
  const { position, requestCurrentLocation } = useGeolocation();

  const savedSearch = (() => {
    if (location.state?.pickup || location.state?.destination) {
      return location.state;
    }
    try {
      const raw = sessionStorage.getItem('rt_passenger_search');
      return raw ? JSON.parse(raw) : null;
    } catch {
      return null;
    }
  })();

  const [pickup, setPickup] = useState(savedSearch?.pickup || null);
  const [destination, setDestination] = useState(savedSearch?.destination || null);
  const [pickerMode, setPickerMode] = useState(null); // 'pickup' | 'destination' | null
  const [locating, setLocating] = useState(false);
  const [recentHistory, setRecentHistory] = useState([]);
  const [error, setError] = useState(null);

  const guestActiveTracking = (() => {
    try {
      const raw = sessionStorage.getItem('guest_active_tracking');
      return raw ? JSON.parse(raw) : null;
    } catch {
      return null;
    }
  })();

  const loadHistory = useCallback(async () => {
    if (!isAuthenticated) {
      setRecentHistory([]);
      return;
    }
    try {
      const res = await passengerService.getHistory(0, 4);
      setRecentHistory(res?.content || []);
    } catch {
      // non-fatal
    }
  }, [isAuthenticated]);

  useEffect(() => {
    loadHistory();
  }, [loadHistory]);

  const handleUseCurrentLocation = async () => {
    setError(null);
    setLocating(true);
    try {
      const coords = await requestCurrentLocation();
      let name = `${coords.lat.toFixed(5)}, ${coords.lon.toFixed(5)}`;
      try {
        const rev = await locationApiService.reverse(coords.lat, coords.lon);
        if (rev?.formattedAddress || rev?.name) {
          name = rev.formattedAddress || rev.name;
        }
      } catch {
        // fallback to coordinates string
      }
      // Lock pickup to the confirmed coordinate snapshot rather than shifting as user walks
      setPickup({ lat: coords.lat, lon: coords.lon, name });
    } catch (err) {
      setError(err?.message || 'Unable to access GPS. You can still enter your pickup manually.');
    } finally {
      setLocating(false);
    }
  };

  const handleSearch = (e) => {
    e.preventDefault();
    setError(null);
    if (!pickup || !destination) {
      setError('Please confirm both a pickup location and destination.');
      return;
    }
    sessionStorage.setItem('rt_passenger_search', JSON.stringify({ pickup, destination }));
    navigate('/passenger/available-buses', { state: { pickup, destination } });
  };

  return (
    <div className="space-y-5 sm:space-y-6">
      <div>
        <h1 className="text-xl sm:text-2xl font-semibold text-[#0F172A]">Welcome, {user?.fullName || 'Guest'}</h1>
        <p className="text-sm text-[#64748B]">
          Find approaching buses from your stop, intermediate town, or eligible roadside pickup point.
        </p>
      </div>

      <LocationPermissionCard />

      {/* Find Your Bus Card */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-5 sm:gap-6 items-start">
        <form
          onSubmit={handleSearch}
          className="lg:col-span-7 bg-white border border-[#E2E8F0] rounded-2xl p-4 sm:p-6 space-y-5 min-w-0"
        >
          <div className="flex items-center gap-2.5">
            <Search className="w-5 h-5 text-[#D97706]" />
            <h2 className="text-lg font-semibold text-[#0F172A]">Find Your Bus</h2>
          </div>

          <div className="space-y-2">
            <LocationAutocompleteInput
              id="pickupInput"
              label="Pickup Location"
              placeholder="Enter bus stop, town, or landmark..."
              value={pickup}
              onSelect={setPickup}
              biasLat={position?.lat}
              biasLon={position?.lon}
              required
            />
            <div className="flex flex-wrap items-center gap-3 pt-1">
              <button
                type="button"
                onClick={handleUseCurrentLocation}
                disabled={locating}
                className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-amber-50 text-[#D97706] text-xs font-semibold hover:bg-amber-100 disabled:opacity-60 cursor-pointer"
              >
                <Crosshair className="w-3.5 h-3.5" />
                {locating ? 'Detecting GPS...' : 'Use Current Location'}
              </button>
              <button
                type="button"
                onClick={() => setPickerMode(pickerMode === 'pickup' ? null : 'pickup')}
                className="text-xs font-semibold text-[#64748B] hover:text-[#D97706] cursor-pointer"
              >
                {pickerMode === 'pickup' ? 'Close map picker' : 'Select pickup on map'}
              </button>
            </div>
          </div>

          <div className="space-y-2">
            <LocationAutocompleteInput
              id="destInput"
              label="Destination"
              placeholder="Enter destination city or stop..."
              value={destination}
              onSelect={setDestination}
              biasLat={pickup?.lat ?? position?.lat}
              biasLon={pickup?.lon ?? position?.lon}
              required
            />
            <button
              type="button"
              onClick={() => setPickerMode(pickerMode === 'destination' ? null : 'destination')}
              className="text-xs font-semibold text-[#64748B] hover:text-[#D97706] cursor-pointer"
            >
              {pickerMode === 'destination' ? 'Close map picker' : 'Select destination on map'}
            </button>
          </div>

          {error && <div className="p-3 rounded-lg bg-red-50 border border-red-200 text-xs text-[#DC2626]">{error}</div>}

          <button
            type="submit"
            className="w-full h-11 rounded-lg bg-[#F5A623] hover:bg-[#E09416] text-white text-sm font-semibold inline-flex items-center justify-center gap-2 cursor-pointer"
          >
            <Search className="w-4 h-4" />
            Search Buses
          </button>
        </form>

        {/* Right side Map Picker / Guide */}
        <div className="lg:col-span-5 bg-white border border-[#E2E8F0] rounded-2xl p-4 sm:p-6 space-y-3 min-w-0">
          {pickerMode ? (
            <>
              <div className="flex items-center justify-between gap-2">
                <h3 className="text-sm font-semibold text-[#0F172A]">
                  Pick {pickerMode === 'pickup' ? 'Pickup Location' : 'Destination'} on Map
                </h3>
                <button
                  type="button"
                  onClick={() => setPickerMode(null)}
                  className="text-xs font-semibold text-[#D97706] cursor-pointer shrink-0"
                >
                  Done
                </button>
              </div>
              <LocationPicker
                selected={pickerMode === 'pickup' ? pickup : destination}
                onPick={(picked) => {
                  if (pickerMode === 'pickup') setPickup(picked);
                  if (pickerMode === 'destination') setDestination(picked);
                }}
                className="h-[50vh] min-h-[280px] sm:h-[340px] w-full"
              />
            </>
          ) : (
            <div className="space-y-3">
              <div className="w-10 h-10 rounded-lg bg-amber-50 text-[#D97706] flex items-center justify-center">
                <MapPin className="w-5 h-5" />
              </div>
              <h3 className="text-base font-semibold text-[#0F172A]">Intermediate &amp; Roadside Matching</h3>
              <p className="text-xs text-[#64748B] leading-relaxed">
                Our MySQL 8 spatial matcher checks active buses heading in your exact travel direction that have not
                yet passed your pickup point. Buses on opposite sides of divided highways or travelling away are
                automatically filtered out.
              </p>
              <Link
                to="/passenger/live-tracking"
                className="inline-flex items-center gap-1.5 text-xs font-semibold text-[#D97706] hover:underline pt-1"
              >
                <Navigation className="w-3.5 h-3.5" />
                Open Active Live Tracking
              </Link>
            </div>
          )}
        </div>
      </div>

      {/* Recent Tracking History */}
      <div className="bg-white border border-[#E2E8F0] rounded-2xl p-4 sm:p-6 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h2 className="text-lg font-semibold text-[#0F172A]">Recent Tracking History</h2>
          {isAuthenticated ? (
            <Link to="/passenger/history" className="text-sm font-semibold text-[#D97706] hover:underline">
              View All
            </Link>
          ) : (
            <Link
              to="/passenger/login"
              state={{ from: '/passenger/dashboard' }}
              className="text-sm font-semibold text-amber-600 hover:underline"
            >
              Login / Sign Up
            </Link>
          )}
        </div>

        {!isAuthenticated ? (
          <div className="space-y-2.5">
            <p className="text-sm text-[#64748B]">
              You can search buses and track live without an account. Sign in anytime to save your tracking history across trips.
            </p>
            {guestActiveTracking?.tripId && (
              <Link
                to={`/passenger/live-tracking?tripId=${guestActiveTracking.tripId}`}
                className="inline-flex items-center gap-1.5 text-xs font-semibold text-[#D97706] hover:underline"
              >
                Resume Current Live Tracking <ArrowRight className="w-3.5 h-3.5" />
              </Link>
            )}
          </div>
        ) : recentHistory.length === 0 ? (
          <p className="text-sm text-[#64748B]">You have not tracked any buses yet.</p>
        ) : (
          <div className="divide-y divide-[#E2E8F0]">
            {recentHistory.map((item) => (
              <div key={item.trackingId} className="py-3 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-2.5">
                <div className="min-w-0">
                  <p className="text-sm font-semibold text-[#0F172A] break-words">
                    {item.busName} ({item.registrationNumber})
                  </p>
                  <p className="text-xs text-[#64748B] break-words">
                    {item.pickupName} → {item.passengerDestinationName} • {formatTimestamp(item.trackingStartedAt)}
                  </p>
                </div>
                <div className="flex flex-wrap items-center gap-2 shrink-0">
                  <StatusBadge status={item.trackingLifecycleStatus} />
                  {item.tripStatus === 'ACTIVE' && (
                    <Link
                      to={`/passenger/live-tracking?trackingId=${item.trackingId}`}
                      className="text-xs font-semibold text-[#D97706] inline-flex items-center gap-1 hover:underline"
                    >
                      Open <ArrowRight className="w-3.5 h-3.5" />
                    </Link>
                  )}
                </div>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}
