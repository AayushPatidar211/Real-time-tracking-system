import L from 'leaflet';

function createPinIcon(color, label, size = 28) {
  return L.divIcon({
    className: 'custom-transport-marker',
    html: `<div style="display:flex;align-items:center;justify-content:center;width:${size}px;height:${size}px;border-radius:9999px;background:${color};color:#fff;border:2.5px solid #fff;box-shadow:0 2px 6px rgba(15,23,42,0.35);font-size:11px;font-weight:700;">${label}</div>`,
    iconSize: [size, size],
    iconAnchor: [size / 2, size / 2],
    popupAnchor: [0, -size / 2],
  });
}

export const busMarkerIcon = L.divIcon({
  className: 'custom-bus-marker',
  html: `<div style="display:flex;align-items:center;justify-content:center;width:36px;height:36px;border-radius:9999px;background:#1677FF;color:#fff;border:3px solid #fff;box-shadow:0 3px 10px rgba(22,119,255,0.45);font-size:12px;font-weight:700;">BUS</div>`,
  iconSize: [36, 36],
  iconAnchor: [18, 18],
  popupAnchor: [0, -18],
});

export const startMarkerIcon = createPinIcon('#1677FF', 'S', 26);
export const pickupMarkerIcon = createPinIcon('#16A34A', 'P', 28);
export const destinationMarkerIcon = createPinIcon('#DC2626', 'D', 28);
export const stopMarkerIcon = createPinIcon('#64748B', '•', 20);
export const approvedPickupMarkerIcon = createPinIcon('#F59E0B', '+', 22);
export const userLocationMarkerIcon = createPinIcon('#2563EB', 'U', 24);
