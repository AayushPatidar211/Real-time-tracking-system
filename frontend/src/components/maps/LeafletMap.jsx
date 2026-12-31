import L from 'leaflet';
import { LocateFixed } from 'lucide-react';
import { useCallback, useEffect, useMemo, useState } from 'react';
import { MapContainer, TileLayer, useMap } from 'react-leaflet';
import { getTileUrlTemplate, isValidLatLon } from '../../utils/geoUtils';

const DEFAULT_CENTER = [22.7196, 75.8577]; // Central India default view when no bounds supplied

function MapBoundsFitter({ boundsPoints, recenterSignal }) {
  const map = useMap();

  const validPoints = useMemo(
    () =>
      (boundsPoints || []).filter(
        (pt) => Array.isArray(pt) && pt.length >= 2 && isValidLatLon(pt[0], pt[1])
      ),
    [boundsPoints]
  );

  const boundsKey = useMemo(
    () => validPoints.map(([lat, lon]) => `${Number(lat).toFixed(6)},${Number(lon).toFixed(6)}`).join('|'),
    [validPoints]
  );

  const fitBoundsToPoints = useCallback(() => {
    map.invalidateSize({ animate: false });
    if (validPoints.length >= 2) {
      const bounds = L.latLngBounds(validPoints);
      if (bounds.isValid()) {
        map.fitBounds(bounds, { padding: [36, 36], maxZoom: 15, animate: false });
      }
    } else if (validPoints.length === 1) {
      map.setView(validPoints[0], 14, { animate: false });
    }
  }, [map, validPoints]);

  useEffect(() => {
    const container = map.getContainer();
    let observer = null;
    if (typeof ResizeObserver !== 'undefined' && container) {
      observer = new ResizeObserver(() => {
        fitBoundsToPoints();
      });
      observer.observe(container);
    }

    const timer = setTimeout(() => {
      fitBoundsToPoints();
    }, 150);

    return () => {
      clearTimeout(timer);
      if (observer) observer.disconnect();
    };
  }, [map, fitBoundsToPoints, boundsKey, recenterSignal]);

  useEffect(() => {
    fitBoundsToPoints();
  }, [fitBoundsToPoints, boundsKey, recenterSignal]);

  return null;
}

export function LeafletMap({
  center = DEFAULT_CENTER,
  zoom = 12,
  boundsPoints,
  recenterSignal = 0,
  onRecenter,
  className = 'h-[400px] w-full',
  children,
}) {
  const [tileError, setTileError] = useState(false);

  return (
    <div className={`relative rounded-xl overflow-hidden border border-[#E2E8F0] bg-slate-100 ${className}`}>
      <MapContainer center={center} zoom={zoom} scrollWheelZoom className="w-full h-full">
        <TileLayer
          url={getTileUrlTemplate()}
          attribution='Powered by <a href="https://www.geoapify.com/" target="_blank" rel="noreferrer">Geoapify</a> | &copy; <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noreferrer">OpenStreetMap</a> contributors'
          eventHandlers={{
            tileerror: () => setTileError(true),
            tileload: () => setTileError(false),
            load: () => setTileError(false),
          }}
        />
        <MapBoundsFitter boundsPoints={boundsPoints} recenterSignal={recenterSignal} />
        {children}
      </MapContainer>

      {onRecenter && (
        <button
          type="button"
          onClick={onRecenter}
          title="Recenter map"
          aria-label="Recenter map"
          className="absolute top-3 right-3 z-[400] bg-white border border-[#CBD5E1] hover:bg-slate-50 text-[#0F172A] px-3 py-2 rounded-lg shadow-sm text-xs font-semibold inline-flex items-center gap-1.5 cursor-pointer"
        >
          <LocateFixed className="w-4 h-4 text-[#D97706]" />
          Recenter
        </button>
      )}

      {tileError && (
        <div className="absolute bottom-2 left-2 z-[400] bg-amber-50/95 border border-amber-200 text-amber-900 text-xs px-3 py-1.5 rounded-lg shadow-sm">
          Map tiles unavailable. Verify backend Geoapify API key configuration.
        </div>
      )}
    </div>
  );
}
