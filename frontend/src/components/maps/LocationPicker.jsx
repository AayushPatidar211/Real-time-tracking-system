import { useMapEvents, Marker, Popup } from 'react-leaflet';
import { locationApiService } from '../../services/passengerService';
import { LeafletMap } from './LeafletMap';
import { pickupMarkerIcon } from './MapIcons';

function ClickHandler({ onPick }) {
  useMapEvents({
    async click(e) {
      const { lat, lng } = e.latlng;
      try {
        const place = await locationApiService.reverse(lat, lng);
        onPick({
          lat,
          lon: lng,
          name: place?.formattedAddress || place?.name || `${lat.toFixed(5)}, ${lng.toFixed(5)}`,
        });
      } catch {
        onPick({
          lat,
          lon: lng,
          name: `${lat.toFixed(5)}, ${lng.toFixed(5)}`,
        });
      }
    },
  });
  return null;
}

export function LocationPicker({ selected, onPick, className = 'h-[50vh] min-h-[280px] sm:h-[340px] w-full' }) {
  const center = selected ? [selected.lat, selected.lon] : [22.7196, 75.8577];
  const boundsPoints = selected ? [[selected.lat, selected.lon]] : undefined;

  return (
    <div className="space-y-1.5">
      <LeafletMap center={center} zoom={13} boundsPoints={boundsPoints} className={className}>
        <ClickHandler onPick={onPick} />
        {selected && (
          <Marker position={[selected.lat, selected.lon]} icon={pickupMarkerIcon}>
            <Popup>{selected.name}</Popup>
          </Marker>
        )}
      </LeafletMap>
      <p className="text-xs text-[#64748B]">Tip: Click anywhere on the map to select a location precisely.</p>
    </div>
  );
}
