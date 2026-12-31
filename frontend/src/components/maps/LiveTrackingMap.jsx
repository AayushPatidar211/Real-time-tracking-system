import { useEffect, useMemo, useRef, useState } from 'react';
import { Marker, Polyline, Popup } from 'react-leaflet';
import { flattenLeafletPoints, geoJsonLinesToLeaflet } from '../../utils/geoUtils';
import { LeafletMap } from './LeafletMap';
import {
  approvedPickupMarkerIcon,
  busMarkerIcon,
  destinationMarkerIcon,
  pickupMarkerIcon,
  stopMarkerIcon,
} from './MapIcons';

function SmoothBusMarker({ lat, lon, label }) {
  const [renderPos, setRenderPos] = useState([lat, lon]);
  const prevPosRef = useRef([lat, lon]);
  const currentPosRef = useRef([lat, lon]);
  const rafRef = useRef(null);

  useEffect(() => {
    const startPos = currentPosRef.current || prevPosRef.current;
    const endPos = [lat, lon];
    if (startPos[0] === endPos[0] && startPos[1] === endPos[1]) return undefined;

    const startTime = performance.now();
    const duration = 900;

    const step = (now) => {
      const progress = Math.min(1, (now - startTime) / duration);
      const nextLat = startPos[0] + (endPos[0] - startPos[0]) * progress;
      const nextLon = startPos[1] + (endPos[1] - startPos[1]) * progress;
      const nextPos = [nextLat, nextLon];
      currentPosRef.current = nextPos;
      setRenderPos(nextPos);
      if (progress < 1) {
        rafRef.current = requestAnimationFrame(step);
      } else {
        prevPosRef.current = endPos;
        currentPosRef.current = endPos;
      }
    };

    rafRef.current = requestAnimationFrame(step);
    return () => {
      if (rafRef.current) cancelAnimationFrame(rafRef.current);
      prevPosRef.current = currentPosRef.current;
    };
  }, [lat, lon]);

  return (
    <Marker position={renderPos} icon={busMarkerIcon}>
      <Popup>{label}</Popup>
    </Marker>
  );
}

function buildBoundsPoints(routeLines, busLocation, pickup, destination) {
  const pts = [...flattenLeafletPoints(routeLines)];
  if (busLocation?.lat != null && busLocation?.lon != null) {
    pts.push([busLocation.lat, busLocation.lon]);
  }
  if (pickup?.lat != null && pickup?.lon != null) {
    pts.push([pickup.lat, pickup.lon]);
  }
  if (destination?.lat != null && destination?.lon != null) {
    pts.push([destination.lat, destination.lon]);
  }
  return pts.length > 0 ? pts : null;
}

function LiveTrackingMapInner({
  routeLines,
  busLocation,
  busLabel = 'Live Bus',
  pickup,
  destination,
  stops = [],
  approvedPickupPoints = [],
  className = 'h-[50vh] min-h-[280px] sm:h-[420px] lg:h-[560px] w-full',
}) {
  const [boundsPoints, setBoundsPoints] = useState(() =>
    buildBoundsPoints(routeLines, busLocation, pickup, destination)
  );
  const [recenterSignal, setRecenterSignal] = useState(0);

  const handleRecenter = () => {
    setBoundsPoints(buildBoundsPoints(routeLines, busLocation, pickup, destination));
    setRecenterSignal((n) => n + 1);
  };

  return (
    <LeafletMap
      boundsPoints={boundsPoints}
      recenterSignal={recenterSignal}
      onRecenter={handleRecenter}
      className={className}
    >
      {routeLines.map((line, idx) => (
        <Polyline
          key={`track-line-${idx}`}
          positions={line}
          pathOptions={{ color: '#F5A623', weight: 5, opacity: 0.9 }}
        />
      ))}

      {stops.map((stop, idx) => (
        <Marker key={`stop-${stop.id || idx}`} position={[stop.lat, stop.lon]} icon={stopMarkerIcon}>
          <Popup>
            Stop {stop.stopOrder || idx + 1}: {stop.stopName}
          </Popup>
        </Marker>
      ))}

      {approvedPickupPoints.map((pt, idx) => (
        <Marker key={`ap-${pt.id || idx}`} position={[pt.lat, pt.lon]} icon={approvedPickupMarkerIcon}>
          <Popup>Approved Pickup: {pt.locationName}</Popup>
        </Marker>
      ))}

      {pickup && (
        <Marker position={[pickup.lat, pickup.lon]} icon={pickupMarkerIcon}>
          <Popup>Pickup: {pickup.name}</Popup>
        </Marker>
      )}

      {destination && (
        <Marker position={[destination.lat, destination.lon]} icon={destinationMarkerIcon}>
          <Popup>Destination: {destination.name}</Popup>
        </Marker>
      )}

      {busLocation?.lat != null && busLocation?.lon != null && (
        <SmoothBusMarker lat={busLocation.lat} lon={busLocation.lon} label={busLabel} />
      )}
    </LeafletMap>
  );
}

export function LiveTrackingMap({
  tripKey,
  routeCoordinates,
  busLocation,
  busLabel = 'Live Bus',
  pickup,
  destination,
  stops = [],
  approvedPickupPoints = [],
  className = 'h-[50dvh] lg:h-[680px] w-full',
}) {
  const routeLines = useMemo(() => geoJsonLinesToLeaflet(routeCoordinates), [routeCoordinates]);
  const effectiveKey =
    tripKey ||
    `${pickup?.lat ?? ''}:${pickup?.lon ?? ''}:${destination?.lat ?? ''}:${destination?.lon ?? ''}:${routeLines.length}`;

  return (
    <LiveTrackingMapInner
      key={effectiveKey}
      routeLines={routeLines}
      busLocation={busLocation}
      busLabel={busLabel}
      pickup={pickup}
      destination={destination}
      stops={stops}
      approvedPickupPoints={approvedPickupPoints}
      className={className}
    />
  );
}
