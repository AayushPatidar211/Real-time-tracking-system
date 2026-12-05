import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it } from 'vitest';
import { StatusBadge } from '../components/common/StatusBadge';
import { AuthContext } from '../context/AuthContext';
import { LandingPage } from '../pages/LandingPage';
import { formatDistance, formatDuration, formatPickupPolicy } from '../utils/formatters';
import { geoJsonLinesToLeaflet, haversineMeters } from '../utils/geoUtils';

describe('Geo & formatting utilities', () => {
  it('converts GeoJSON [lon, lat] coordinates to Leaflet [lat, lon] order', () => {
    const geoJson = [
      [
        [75.8577, 22.7196],
        [75.7849, 23.1765],
      ],
    ];
    const leaflet = geoJsonLinesToLeaflet(geoJson);
    expect(leaflet).toEqual([
      [
        [22.7196, 75.8577],
        [23.1765, 75.7849],
      ],
    ]);
  });

  it('formats distances, durations, and pickup policies accurately', () => {
    expect(formatDistance(450)).toBe('450 m');
    expect(formatDistance(12460)).toBe('12.5 km');
    expect(formatDuration(3660)).toBe('1h 1m');
    expect(formatPickupPolicy('FIXED_STOPS')).toBe('Fixed Stops Only');
    expect(haversineMeters(22.7196, 75.8577, 23.1765, 75.7849)).toBeGreaterThan(45000);
  });
});

describe('UI Components', () => {
  it('renders LandingPage with Driver and Passenger entry points and no admin UI', () => {
    render(
      <MemoryRouter>
        <AuthContext.Provider value={{ user: null, isAuthenticated: false }}>
          <LandingPage />
        </AuthContext.Provider>
      </MemoryRouter>
    );

    expect(screen.getAllByText(/Real-Time Public Transport Tracking System/i).length).toBeGreaterThan(0);
    expect(screen.getByRole('link', { name: /Continue as Passenger/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Continue as Driver/i })).toBeInTheDocument();
    expect(screen.queryByText(/Admin/i)).not.toBeInTheDocument();
  });

  it('renders StatusBadge labels clearly', () => {
    render(<StatusBadge status="DELAYED" />);
    expect(screen.getByText('DELAYED')).toBeInTheDocument();
  });
});
