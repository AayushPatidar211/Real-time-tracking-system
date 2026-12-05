import L from 'leaflet';
import { LocateFixed } from 'lucide-react';
import { useEffect, useState } from 'react';
import { MapContainer, TileLayer, useMap } from 'react-leaflet';
import { getTileUrlTemplate } from '../../utils/geoUtils';

const DEFAULT_CENTER = [22.7196, 75.8577]; // Central India default view when no bounds supplied

function MapBehaviorController({ boundsPoints, recenterSignal }) {
  const map = useMap();

  useEffect(() => {
    const timer = setTimeout(() => {
      map.invalidateSize();
    }, 150);
    return () => clearTimeout(timer);
  }, [map]);

  useEffect(() => {
    if (boundsPoints && boundsPoints.length >= 2) {
      const bounds = L.latLngBounds(boundsPoints);
      if (bounds.isValid()) {
        map.fitBounds(bounds, { padding: [40, 40], maxZoom: 15 });
      }
    } else if (boundsPoints && boundsPoints.length === 1) {
      map.setView(boundsPoints[0], 14);
    }
  }, [map, JSON.stringify(boundsPoints), recenterSignal]);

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
        <MapBehaviorController boundsPoints={boundsPoints} recenterSignal={recenterSignal} />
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
          <LocateFixed className="w-4 h-4 text-[#1677FF]" />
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
