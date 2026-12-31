import { Loader2, MapPin, Search, X } from 'lucide-react';
import { useEffect, useRef, useState } from 'react';
import { locationApiService } from '../../services/passengerService';

export function LocationAutocompleteInput({
  label,
  placeholder = 'Search city, bus stop, or landmark...',
  value,
  onSelect,
  biasLat,
  biasLon,
  required = false,
  id,
}) {
  const [query, setQuery] = useState(value?.name || '');
  const [suggestions, setSuggestions] = useState([]);
  const [open, setOpen] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);
  const wrapperRef = useRef(null);
  const debounceRef = useRef(null);
  const abortRef = useRef(null);
  const requestSeqRef = useRef(0);
  const prevValueRef = useRef(value);

  useEffect(() => {
    const prevValue = prevValueRef.current;
    prevValueRef.current = value;

    const timer = setTimeout(() => {
      if (value?.name && value.name !== query) {
        setQuery(value.name);
      } else if (!value && prevValue) {
        setQuery('');
        setSuggestions([]);
        setOpen(false);
      }
    }, 0);
    return () => clearTimeout(timer);
  }, [value, query]);

  useEffect(() => {
    const handleOutside = (e) => {
      if (wrapperRef.current && !wrapperRef.current.contains(e.target)) {
        setOpen(false);
      }
    };
    document.addEventListener('mousedown', handleOutside);
    return () => {
      document.removeEventListener('mousedown', handleOutside);
      if (debounceRef.current) clearTimeout(debounceRef.current);
      if (abortRef.current) abortRef.current.abort();
    };
  }, []);

  const handleChange = (e) => {
    const text = e.target.value;
    setQuery(text);
    setError(null);
    if (value && text !== value.name) {
      onSelect(null);
    }

    if (debounceRef.current) clearTimeout(debounceRef.current);
    if (abortRef.current) abortRef.current.abort();
    if (text.trim().length < 2) {
      requestSeqRef.current += 1;
      setLoading(false);
      setSuggestions([]);
      setOpen(false);
      return;
    }

    const reqId = ++requestSeqRef.current;
    debounceRef.current = setTimeout(async () => {
      const controller = new AbortController();
      abortRef.current = controller;
      setLoading(true);
      try {
        const results = await locationApiService.autocomplete(
          text.trim(),
          biasLat,
          biasLon,
          controller.signal
        );
        if (reqId !== requestSeqRef.current) return;
        setSuggestions(results || []);
        setOpen(true);
      } catch (err) {
        if (err?.name === 'CanceledError' || err?.code === 'ERR_CANCELED') return;
        if (reqId !== requestSeqRef.current) return;
        setError('Could not fetch location suggestions. Check connection or Geoapify config.');
        setSuggestions([]);
      } finally {
        if (reqId === requestSeqRef.current) {
          setLoading(false);
        }
      }
    }, 350);
  };

  const handlePick = (place) => {
    if (debounceRef.current) clearTimeout(debounceRef.current);
    if (abortRef.current) abortRef.current.abort();
    requestSeqRef.current += 1;
    const name = place.formattedAddress || place.name;
    setQuery(name);
    setOpen(false);
    setSuggestions([]);
    onSelect({
      name,
      lat: place.lat,
      lon: place.lon,
    });
  };

  const handleClear = () => {
    if (debounceRef.current) clearTimeout(debounceRef.current);
    if (abortRef.current) abortRef.current.abort();
    requestSeqRef.current += 1;
    setQuery('');
    setSuggestions([]);
    setOpen(false);
    setLoading(false);
    onSelect(null);
  };

  return (
    <div ref={wrapperRef} className="relative min-w-0">
      {label && (
        <label htmlFor={id} className="block text-sm font-medium text-[#0F172A] mb-1.5">
          {label} {required && <span className="text-[#DC2626]">*</span>}
        </label>
      )}
      <div className="relative">
        <Search className="w-4 h-4 text-[#94A3B8] absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none" />
        <input
          id={id}
          type="text"
          value={query}
          onChange={handleChange}
          onFocus={() => suggestions.length > 0 && setOpen(true)}
          placeholder={placeholder}
          autoComplete="off"
          className={`w-full min-h-[44px] h-11 pl-9 ${
            loading || query ? 'pr-9' : 'pr-3'
          } rounded-lg border border-[#CBD5E1] bg-white text-[13px] sm:text-sm text-[#0F172A] placeholder:text-[#94A3B8] focus:border-[#F5A623] focus:outline-none`}
        />
        {loading && (
          <Loader2 className="w-4 h-4 text-[#D97706] animate-spin absolute right-3 top-1/2 -translate-y-1/2" />
        )}
        {!loading && query && (
          <button
            type="button"
            onClick={handleClear}
            aria-label="Clear location"
            className="absolute right-2.5 top-1/2 -translate-y-1/2 p-1 text-[#64748B] hover:text-[#0F172A] cursor-pointer"
          >
            <X className="w-4 h-4" />
          </button>
        )}
      </div>

      {value?.lat != null && value?.lon != null && (
        <p className="mt-1 text-xs text-[#16A34A] flex items-center gap-1">
          <MapPin className="w-3 h-3 shrink-0" />
          Confirmed ({value.lat.toFixed(4)}, {value.lon.toFixed(4)})
        </p>
      )}

      {error && <p className="mt-1 text-xs text-[#DC2626]">{error}</p>}

      {open && suggestions.length > 0 && (
        <ul
          role="listbox"
          className="absolute left-0 right-0 z-[600] w-full max-w-full mt-1 bg-white border border-[#E2E8F0] rounded-xl shadow-lg max-h-60 overflow-y-auto divide-y divide-[#F1F5F9]"
        >
          {suggestions.map((place, idx) => (
            <li key={`${place.placeId || idx}-${place.lat}-${place.lon}`}>
              <button
                type="button"
                onClick={() => handlePick(place)}
                className="w-full text-left px-3.5 py-2.5 hover:bg-amber-50 transition-colors flex items-start gap-2.5 cursor-pointer"
              >
                <MapPin className="w-4 h-4 text-[#D97706] mt-0.5 shrink-0" />
                <div className="min-w-0 flex-1">
                  <p className="text-sm font-medium text-[#0F172A] truncate">{place.name}</p>
                  {place.formattedAddress && (
                    <p className="text-xs text-[#64748B] truncate">{place.formattedAddress}</p>
                  )}
                </div>
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
