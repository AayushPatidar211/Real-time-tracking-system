import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { MyBuses } from '../pages/driver/MyBuses';
import { busService } from '../services/busService';

describe('MyBuses 1 active bus per driver limit', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('enables Add Bus link when driver has no registered buses', async () => {
    vi.spyOn(busService, 'getMyBuses').mockResolvedValue([]);

    render(
      <MemoryRouter>
        <MyBuses />
      </MemoryRouter>
    );

    const addLink = await screen.findByRole('link', { name: /Add Bus/i });
    expect(addLink).toHaveAttribute('href', '/driver/buses/new');
    expect(
      screen.queryByText(/You can register 1 bus at a time\. Edit your current bus or delete it to add a different one\./i)
    ).not.toBeInTheDocument();
  });

  it('disables Add Bus with notice when 1 bus exists and re-enables it after soft deletion', async () => {
    vi.spyOn(busService, 'getMyBuses')
      .mockResolvedValueOnce([
        {
          id: 'bus-1',
          busName: 'Malwa Express',
          registrationNumber: 'MP09AB1234',
          driverName: 'Ramesh Sharma',
          ownershipVerificationStatus: 'OWNERSHIP_UNVERIFIED',
          inActiveTrip: false,
        },
      ])
      .mockResolvedValueOnce([]);
    const deleteSpy = vi.spyOn(busService, 'deleteBus').mockResolvedValue(undefined);

    render(
      <MemoryRouter>
        <MyBuses />
      </MemoryRouter>
    );

    expect(await screen.findByText('Malwa Express')).toBeInTheDocument();
    const disabledAddBtn = screen.getByRole('button', { name: /Add Bus/i });
    expect(disabledAddBtn).toBeDisabled();
    expect(disabledAddBtn).toHaveAttribute(
      'title',
      'Only 1 bus allowed at a time. Delete your current bus to add a new one.'
    );
    expect(
      screen.getByText(/You can register 1 bus at a time\. Edit your current bus or delete it to add a different one\./i)
    ).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /^Delete$/i }));
    fireEvent.click(screen.getByRole('button', { name: /Delete Bus/i }));

    expect(deleteSpy).toHaveBeenCalledWith('bus-1');
    const reEnabledAddLink = await screen.findByRole('link', { name: /Add Bus/i });
    expect(reEnabledAddLink).toHaveAttribute('href', '/driver/buses/new');
    expect(
      screen.queryByText(/You can register 1 bus at a time\. Edit your current bus or delete it to add a different one\./i)
    ).not.toBeInTheDocument();
  });
});
