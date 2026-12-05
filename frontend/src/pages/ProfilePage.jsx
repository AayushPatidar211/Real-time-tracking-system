import { zodResolver } from '@hookform/resolvers/zod';
import { ShieldAlert } from 'lucide-react';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { useNavigate } from 'react-router-dom';
import { z } from 'zod';
import { StatusBadge } from '../components/common/StatusBadge';
import { useAuth } from '../hooks/useAuth';
import { extractErrorMessage } from '../services/api';

const profileSchema = z.object({
  fullName: z.string().min(2, 'Full name must be at least 2 characters').max(120),
});

const passwordSchema = z
  .object({
    currentPassword: z.string().min(1, 'Current password is required'),
    newPassword: z.string().min(8, 'New password must be at least 8 characters'),
    confirmPassword: z.string().min(1, 'Please confirm your new password'),
  })
  .refine((d) => d.newPassword === d.confirmPassword, {
    message: 'New passwords do not match',
    path: ['confirmPassword'],
  });

export function ProfilePage() {
  const { user, updateProfile, changePassword, logout } = useAuth();
  const navigate = useNavigate();
  const [profileMsg, setProfileMsg] = useState(null);
  const [profileErr, setProfileErr] = useState(null);
  const [pwdMsg, setPwdMsg] = useState(null);
  const [pwdErr, setPwdErr] = useState(null);

  const profileForm = useForm({
    resolver: zodResolver(profileSchema),
    defaultValues: { fullName: user?.fullName || '' },
  });

  const passwordForm = useForm({
    resolver: zodResolver(passwordSchema),
    defaultValues: { currentPassword: '', newPassword: '', confirmPassword: '' },
  });

  const onSaveProfile = async (values) => {
    setProfileMsg(null);
    setProfileErr(null);
    try {
      await updateProfile(values);
      setProfileMsg('Profile updated successfully.');
    } catch (err) {
      setProfileErr(extractErrorMessage(err));
    }
  };

  const onChangePassword = async (values) => {
    setPwdMsg(null);
    setPwdErr(null);
    try {
      await changePassword(values);
      setPwdMsg('Password changed. Redirecting to login...');
      setTimeout(() => navigate(user?.role === 'DRIVER' ? '/driver/login' : '/passenger/login'), 1200);
    } catch (err) {
      setPwdErr(extractErrorMessage(err));
    }
  };

  return (
    <div className="max-w-3xl space-y-6">
      <div>
        <h1 className="text-2xl font-semibold text-[#0F172A]">Account Profile</h1>
        <p className="text-sm text-[#64748B]">Manage your account details and security settings.</p>
      </div>

      <div className="bg-white border border-[#E2E8F0] rounded-xl p-6 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-3 pb-4 border-b border-[#E2E8F0]">
          <div>
            <p className="text-sm text-[#64748B]">Mobile Number</p>
            <p className="text-base font-semibold text-[#0F172A]">{user?.mobileNumber}</p>
          </div>
          <div className="flex items-center gap-2">
            <StatusBadge status={user?.role} />
            <StatusBadge status={user?.verificationStatus || 'UNVERIFIED'} />
          </div>
        </div>

        <div className="bg-amber-50 border border-amber-200 rounded-lg p-3 text-xs text-amber-900 flex items-start gap-2">
          <ShieldAlert className="w-4 h-4 text-amber-600 shrink-0 mt-0.5" />
          <span>
            Mobile verification is currently disabled (<code>OTP_ENABLED=false</code>). Account status remains{' '}
            <strong>Unverified</strong> until verified via an SMS provider.
          </span>
        </div>

        <form onSubmit={profileForm.handleSubmit(onSaveProfile)} className="space-y-4">
          <div>
            <label htmlFor="fullName" className="block text-sm font-medium text-[#0F172A] mb-1.5">
              Full Name
            </label>
            <input
              id="fullName"
              type="text"
              {...profileForm.register('fullName')}
              className="w-full h-11 px-3.5 rounded-lg border border-[#CBD5E1] text-sm focus:border-[#1677FF] focus:outline-none"
            />
            {profileForm.formState.errors.fullName && (
              <p className="text-xs text-[#DC2626] mt-1">{profileForm.formState.errors.fullName.message}</p>
            )}
          </div>

          {profileMsg && <p className="text-sm text-[#16A34A] font-medium">{profileMsg}</p>}
          {profileErr && <p className="text-sm text-[#DC2626]">{profileErr}</p>}

          <button
            type="submit"
            disabled={profileForm.formState.isSubmitting}
            className="px-5 h-11 rounded-lg bg-[#1677FF] hover:bg-[#0958D9] text-white text-sm font-semibold disabled:opacity-60 cursor-pointer"
          >
            {profileForm.formState.isSubmitting ? 'Saving...' : 'Save Profile'}
          </button>
        </form>
      </div>

      <div className="bg-white border border-[#E2E8F0] rounded-xl p-6 space-y-4">
        <h2 className="text-lg font-semibold text-[#0F172A]">Change Password</h2>
        <form onSubmit={passwordForm.handleSubmit(onChangePassword)} className="space-y-4">
          <div>
            <label htmlFor="currentPassword" className="block text-sm font-medium text-[#0F172A] mb-1.5">
              Current Password
            </label>
            <input
              id="currentPassword"
              type="password"
              {...passwordForm.register('currentPassword')}
              className="w-full h-11 px-3.5 rounded-lg border border-[#CBD5E1] text-sm focus:border-[#1677FF] focus:outline-none"
            />
            {passwordForm.formState.errors.currentPassword && (
              <p className="text-xs text-[#DC2626] mt-1">{passwordForm.formState.errors.currentPassword.message}</p>
            )}
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div>
              <label htmlFor="newPassword" className="block text-sm font-medium text-[#0F172A] mb-1.5">
                New Password
              </label>
              <input
                id="newPassword"
                type="password"
                {...passwordForm.register('newPassword')}
                className="w-full h-11 px-3.5 rounded-lg border border-[#CBD5E1] text-sm focus:border-[#1677FF] focus:outline-none"
              />
              {passwordForm.formState.errors.newPassword && (
                <p className="text-xs text-[#DC2626] mt-1">{passwordForm.formState.errors.newPassword.message}</p>
              )}
            </div>

            <div>
              <label htmlFor="confirmPassword" className="block text-sm font-medium text-[#0F172A] mb-1.5">
                Confirm New Password
              </label>
              <input
                id="confirmPassword"
                type="password"
                {...passwordForm.register('confirmPassword')}
                className="w-full h-11 px-3.5 rounded-lg border border-[#CBD5E1] text-sm focus:border-[#1677FF] focus:outline-none"
              />
              {passwordForm.formState.errors.confirmPassword && (
                <p className="text-xs text-[#DC2626] mt-1">{passwordForm.formState.errors.confirmPassword.message}</p>
              )}
            </div>
          </div>

          {pwdMsg && <p className="text-sm text-[#16A34A] font-medium">{pwdMsg}</p>}
          {pwdErr && <p className="text-sm text-[#DC2626]">{pwdErr}</p>}

          <div className="flex flex-wrap items-center justify-between gap-3 pt-1">
            <button
              type="submit"
              disabled={passwordForm.formState.isSubmitting}
              className="px-5 h-11 rounded-lg bg-[#1677FF] hover:bg-[#0958D9] text-white text-sm font-semibold disabled:opacity-60 cursor-pointer"
            >
              {passwordForm.formState.isSubmitting ? 'Updating...' : 'Update Password'}
            </button>
            <button
              type="button"
              onClick={async () => {
                await logout();
                navigate('/');
              }}
              className="px-4 h-11 rounded-lg border border-[#CBD5E1] text-sm font-semibold text-[#0F172A] hover:bg-slate-50 cursor-pointer"
            >
              Logout
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
