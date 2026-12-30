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

  useEffect(() => {
    if (value?.name && value.name !== query) {
      setQuery(value.name);
    }
  }, [value?.name]);

  useEffect(() => {
    const handleOutside = (e) => {
      if (wrapperRef.current && !wrapperRef.current.contains(e.target)) {
        setOpen(false);
      }
    };
    document.addEventListener('mousedown', handleOutside);
    return () => document.removeEventListener('mousedown', handleOutside);
  }, []);

  const handleChange = (e) => {
    const text = e.target.value;
    setQuery(text);
    setError(null);
    if (value && text !== value.name) {
      onSelect(null);
    }

    if (debounceRef.current) clearTimeout(debounceRef.current);
    if (text.trim().length < 2) {
      setSuggestions([]);
      setOpen(false);
      return;
    }

    debounceRef.current = setTimeout(async () => {
      setLoading(true);
      try {
        const results = await locationApiService.autocomplete(text.trim(), biasLat, biasLon);
        setSuggestions(results || []);
        setOpen(true);
      } catch {
        setError('Could not fetch location suggestions. Check connection or Geoapify config.');
        setSuggestions([]);
      } finally {
        setLoading(false);
      }
    }, 350);
  };

  const handlePick = (place) => {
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
    setQuery('');
    setSuggestions([]);
    setOpen(false);
    onSelect(null);
  };

  return (
    <div ref={wrapperRef} className="relative">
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
          className="w-full h-11 pl-9 pr-9 rounded-lg border border-[#CBD5E1] bg-white text-sm text-[#0F172A] placeholder:text-[#94A3B8] focus:border-[#1677FF] focus:outline-none"
        />
        {loading && (
          <Loader2 className="w-4 h-4 text-[#1677FF] animate-spin absolute right-3 top-1/2 -translate-y-1/2" />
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
          className="absolute z-50 w-full mt-1 bg-white border border-[#E2E8F0] rounded-xl shadow-lg max-h-60 overflow-y-auto divide-y divide-[#F1F5F9]"
        >
          {suggestions.map((place, idx) => (
            <li key={`${place.placeId || idx}-${place.lat}-${place.lon}`}>
              <button
                type="button"
                onClick={() => handlePick(place)}
                className="w-full text-left px-3.5 py-2.5 hover:bg-[#EAF2FF] transition-colors flex items-start gap-2.5 cursor-pointer"
              >
                <MapPin className="w-4 h-4 text-[#1677FF] mt-0.5 shrink-0" />
                <div className="min-w-0">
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
