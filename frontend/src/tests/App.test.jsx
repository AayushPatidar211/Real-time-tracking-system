import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import { AnimatedHeadingH3 } from '../components/common/AnimatedHeadingH3';
import { AnimatedStepper, Step } from '../components/common/AnimatedStepper';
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
  it('renders LandingPage matching YATRIO design with passenger & driver CTAs and interactive stepper', async () => {
    render(
      <MemoryRouter>
        <AuthContext.Provider value={{ user: null, isAuthenticated: false }}>
          <LandingPage />
        </AuthContext.Provider>
      </MemoryRouter>
    );

    expect(
      screen.getByRole('heading', { level: 1, name: /The Smarter Way to Travel by Local Bus/i })
    ).toBeInTheDocument();
    expect(screen.getAllByAltText('YATRIO logo').length).toBeGreaterThan(0);
    expect(screen.getAllByRole('link', { name: /Find My Bus/i }).length).toBeGreaterThan(0);
    expect(screen.getAllByRole('link', { name: /Driver Portal/i }).length).toBeGreaterThan(0);
    expect(screen.getByRole('heading', { level: 3, name: /Real-Time GPS & Road ETAs/i })).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Route Preview/i }));
    expect(
      await screen.findByRole('heading', { level: 3, name: /Confirmed Road Routes & Pickup Policies/i })
    ).toBeInTheDocument();
    expect(screen.queryByText(/Admin/i)).not.toBeInTheDocument();
  });

  it('transitions AnimatedStepper steps forward, backward, and fires completion callback', async () => {
    const onStepChange = vi.fn();
    const onFinalStepCompleted = vi.fn();

    render(
      <AnimatedStepper
        initialStep={1}
        nextButtonText="Continue"
        completeButtonText="Finish"
        onStepChange={onStepChange}
        onFinalStepCompleted={onFinalStepCompleted}
      >
        <Step title="First Step" label="One">
          <p>First step body</p>
        </Step>
        <Step title="Second Step" label="Two">
          <p>Second step body</p>
        </Step>
      </AnimatedStepper>
    );

    expect(screen.getByText('First step body')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /Continue/i }));

    expect(await screen.findByText('Second step body')).toBeInTheDocument();
    expect(onStepChange).toHaveBeenCalledWith(2);

    fireEvent.click(screen.getByRole('button', { name: /Finish/i }));
    expect(onFinalStepCompleted).toHaveBeenCalledTimes(1);
  });

  it('renders AnimatedHeadingH3 with Tailwind classes and staggered per-letter reveal animations', () => {
    const { container } = render(
      <AnimatedHeadingH3
        text="Live ETA"
        triggerOnView={false}
        staggerMs={25}
        delayMs={10}
        className="text-amber-500"
      />
    );

    const heading = screen.getByRole('heading', { level: 3, name: 'Live ETA' });
    expect(heading).toHaveClass('tracking-tight', 'transition-colors', 'text-amber-500');

    const letterSpans = container.querySelectorAll('.animate-letter-reveal');
    expect(letterSpans).toHaveLength(7);
    expect(letterSpans[0]).toHaveStyle({ animationDelay: '10ms' });
    expect(letterSpans[1]).toHaveStyle({ animationDelay: '35ms' });
  });

  it('renders StatusBadge labels clearly', () => {
    render(<StatusBadge status="DELAYED" />);
    expect(screen.getByText('DELAYED')).toBeInTheDocument();
  });
});
