import { expect, test } from '@playwright/test';

test.describe('Real-Time Public Transport E2E', () => {
  test('landing page renders role entry points without admin portal', async ({ page }) => {
    await page.goto('/');
    await expect(page.getByText('Real-Time Public Transport Tracking System')).toBeVisible();
    await expect(page.getByRole('link', { name: 'Find My Bus' }).first()).toBeVisible();
    await expect(page.getByRole('link', { name: 'Driver Portal' }).first()).toBeVisible();
    await expect(page.getByText('Admin')).toHaveCount(0);
  });

  test('driver & passenger login pages render required fields', async ({ page }) => {
    await page.goto('/driver/login');
    await expect(page.getByRole('heading', { name: 'Driver Login' })).toBeVisible();
    await expect(page.getByLabel('Mobile Number')).toBeVisible();
    await expect(page.getByLabel('Password')).toBeVisible();

    await page.goto('/passenger/login');
    await expect(page.getByRole('heading', { name: 'Passenger Login' })).toBeVisible();
  });
});
