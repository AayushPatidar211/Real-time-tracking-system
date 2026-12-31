import { act, fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { StatusBadge } from '../components/common/StatusBadge';
import { RouteMap } from '../components/maps/RouteMap';
import { MyRoutes } from '../pages/driver/CreateRoute';
import { RoutePreview } from '../pages/driver/RoutePreview';
import api from '../services/api';
import { routeService } from '../services/routeService';
import { geoJsonLinesToLeaflet, toLeafletLatLng } from '../utils/geoUtils';

const fitBoundsMock = vi.fn();
const invalidateSizeMock = vi.fn();
const setViewMock = vi.fn();

vi.mock('react-leaflet', () => ({
  MapContainer: ({ children }) => <div data-testid="leaflet-map">{children}</div>,
  TileLayer: () => <div data-testid="tile-layer" />,
  Polyline: ({ positions }) => (
    <div data-testid="route-polyline" data-points={JSON.stringify(positions)} />
  ),
  Marker: ({ position, children }) => (
    <div data-testid="map-marker" data-position={JSON.stringify(position)}>
      {children}
    </div>
  ),
  Popup: ({ children }) => <div>{children}</div>,
  useMap: () => ({
    fitBounds: fitBoundsMock,
    invalidateSize: invalidateSizeMock,
    setView: setViewMock,
    getContainer: () => document.createElement('div'),
  }),
}));

describe('RoutePreview, RouteMap, Axios timeout & StatusBadge', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    fitBoundsMock.mockClear();
    invalidateSizeMock.mockClear();
    setViewMock.mockClear();
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it('uses a 60000ms Axios timeout to tolerate Render Free cold starts', () => {
    expect(api.defaults.timeout).toBe(60000);
  });

  it('converts GeoJSON [lon, lat] lines to Leaflet [lat, lon] and filters invalid points', () => {
    const converted = geoJsonLinesToLeaflet([
      [
        [75.7885, 23.1765],
        [75.8577, 22.7196],
        [null, 22.9],
      ],
    ]);
    expect(converted).toEqual([
      [
        [23.1765, 75.7885],
        [22.7196, 75.8577],
      ],
    ]);
    expect(toLeafletLatLng('23.1765', '75.7885')).toEqual([23.1765, 75.7885]);
    expect(toLeafletLatLng(120, 75.7)).toBeNull();
  });

  it('draws polyline + start/stop/destination markers and calls invalidateSize + fitBounds on RouteMap', () => {
    render(
      <RouteMap
        coordinates={[
          [
            [75.7885, 23.1765],
            [75.8466, 22.9779],
            [75.8577, 22.7196],
          ],
        ]}
        start={{ name: 'Ujjain', lat: 23.1765, lon: 75.7885 }}
        destination={{ name: 'Indore', lat: 22.7196, lon: 75.8577 }}
        stops={[{ stopName: 'Sanwer', lat: 22.9779, lon: 75.8466, stopOrder: 1 }]}
      />
    );

    const polyline = screen.getByTestId('route-polyline');
    expect(JSON.parse(polyline.dataset.points)).toEqual([
      [23.1765, 75.7885],
      [22.9779, 75.8466],
      [22.7196, 75.8577],
    ]);
    expect(screen.getAllByTestId('map-marker')).toHaveLength(3);
    expect(invalidateSizeMock).toHaveBeenCalled();
    expect(fitBoundsMock).toHaveBeenCalled();
  });

  it('renders StatusBadge with whitespace-nowrap shrink-0 so Confirmed v1 stays single-line', () => {
    render(<StatusBadge status="ACKNOWLEDGED" label="Confirmed v1" />);
    const badge = screen.getByText('Confirmed v1');
    expect(badge).toHaveClass('whitespace-nowrap', 'shrink-0');
  });

  it('shows waking-server message after 5s and prevents duplicate Confirm Route submissions', async () => {
    vi.useFakeTimers();
    let resolveSave;
    const createSpy = vi.spyOn(routeService, 'createRoute').mockImplementation(
      () =>
        new Promise((resolve) => {
          resolveSave = resolve;
        })
    );

    const initialEntry = {
      pathname: '/driver/routes/preview',
      state: {
        draft: {
          startName: 'Ujjain',
          destinationName: 'Indore',
          start: { name: 'Ujjain', lat: 23.1765, lon: 75.7885 },
          destination: { name: 'Indore', lat: 22.7196, lon: 75.8577 },
          stops: [],
          pickupPolicy: 'BOTH',
        },
        preview: {
          routeOptions: [
            {
              coordinates: [
                [
                  [75.7885, 23.1765],
                  [75.8577, 22.7196],
                ],
              ],
              distanceMeters: 55400,
              estimatedDurationSeconds: 4200,
            },
          ],
          previewStops: [],
        },
      },
    };

    render(
      <MemoryRouter initialEntries={[initialEntry]}>
        <Routes>
          <Route path="/driver/routes/preview" element={<RoutePreview />} />
          <Route path="/driver/routes" element={<div>Routes Saved Page</div>} />
        </Routes>
      </MemoryRouter>
    );

    const btn = screen.getByRole('button', { name: /Confirm Route/i });
    fireEvent.click(btn);
    fireEvent.click(btn);
    expect(createSpy).toHaveBeenCalledTimes(1);
    expect(screen.getByRole('button', { name: /Confirming Route/i })).toBeDisabled();

    await act(async () => {
      vi.advanceTimersByTime(5100);
    });
    expect(screen.getByRole('button', { name: /Waking up server, please wait/i })).toBeDisabled();

    await act(async () => {
      resolveSave({ id: 'route-1' });
    });
    expect(screen.getByText('Routes Saved Page')).toBeInTheDocument();
  });

  it('deletes a route immediately from UI in MyRoutes while preserving past trip history notice', async () => {
    vi.spyOn(routeService, 'getMyRoutes')
      .mockResolvedValueOnce([
        {
          id: 'route-1',
          routeName: 'Ujjain to Indore',
          startName: 'Ujjain',
          destinationName: 'Indore',
          distanceMeters: 55400,
          estimatedDurationSeconds: 4200,
          confirmed: true,
          routeVersion: 1,
          pickupPolicy: 'BOTH',
          stops: [],
        },
      ])
      .mockResolvedValueOnce([]);
    const deleteSpy = vi.spyOn(routeService, 'deleteRoute').mockResolvedValue(undefined);

    render(
      <MemoryRouter>
        <MyRoutes />
      </MemoryRouter>
    );

    expect(await screen.findByText('Ujjain to Indore')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /^Delete$/i }));
    expect(screen.getByText(/Past trip history and passenger tracking records will remain preserved/i)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Delete Route/i }));
    expect(deleteSpy).toHaveBeenCalledWith('route-1');
    expect(await screen.findByText(/No Routes Created/i)).toBeInTheDocument();
  });
});
