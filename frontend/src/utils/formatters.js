import { format, formatDistanceToNow } from 'date-fns';

export function formatDistance(meters) {
  if (meters == null || Number.isNaN(meters)) return '—';
  if (meters < 1000) {
    return `${Math.round(meters)} m`;
  }
  return `${(meters / 1000).toFixed(1)} km`;
}

export function formatDuration(seconds) {
  if (seconds == null || Number.isNaN(seconds)) return '—';
  const totalMins = Math.max(0, Math.round(seconds / 60));
  if (totalMins < 60) {
    return `${totalMins} min${totalMins === 1 ? '' : 's'}`;
  }
  const hrs = Math.floor(totalMins / 60);
  const mins = totalMins % 60;
  return mins > 0 ? `${hrs}h ${mins}m` : `${hrs}h`;
}

export function formatSpeed(mps) {
  if (mps == null || Number.isNaN(mps)) return '—';
  const kmh = Math.max(0, Math.round(mps * 3.6));
  return `${kmh} km/h`;
}

export function formatTimestamp(isoString) {
  if (!isoString) return '—';
  try {
    return format(new Date(isoString), 'dd MMM yyyy, hh:mm a');
  } catch {
    return '—';
  }
}

export function formatRelativeTime(isoString) {
  if (!isoString) return 'Never';
  try {
    return formatDistanceToNow(new Date(isoString), { addSuffix: true });
  } catch {
    return '—';
  }
}

export function formatPickupPolicy(policy) {
  switch (policy) {
    case 'FIXED_STOPS':
      return 'Fixed Stops Only';
    case 'FLEXIBLE_PICKUP':
      return 'Flexible Roadside Pickup';
    case 'BOTH':
      return 'Fixed Stops & Flexible Pickup';
    default:
      return policy || '—';
  }
}
