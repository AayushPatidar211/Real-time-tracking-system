import { zodResolver } from '@hookform/resolvers/zod';
import { UserRound } from 'lucide-react';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { z } from 'zod';
import { GoogleSignInButton } from '../../components/auth/GoogleSignInButton';
import { useAuth } from '../../hooks/useAuth';
import { extractErrorMessage } from '../../services/api';

const schema = z
  .object({
    fullName: z.string().min(2, 'Full name is required').max(120),
    mobileNumber: z.string().regex(/^(\+91|91|0)?[6-9]\d{9}$/, 'Enter a valid 10-digit Indian mobile number'),
    password: z.string().min(8, 'Password must be at least 8 characters'),
    confirmPassword: z.string().min(1, 'Please confirm your password'),
  })
  .refine((d) => d.password === d.confirmPassword, {
    message: 'Passwords do not match',
    path: ['confirmPassword'],
  });

export function PassengerSignup() {
  const { register: registerAccount } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [serverError, setServerError] = useState(null);

  const redirectTarget = (() => {
    const from = location.state?.from;
    if (typeof from === 'string' && from.startsWith('/')) return from;
    if (from?.pathname) return `${from.pathname}${from.search || ''}`;
    return '/passenger/dashboard';
  })();

  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm({ resolver: zodResolver(schema) });

  const onSubmit = async (values) => {
    setServerError(null);
    try {
      await registerAccount({ ...values, role: 'PASSENGER' });
      navigate(redirectTarget, { replace: true });
    } catch (err) {
      setServerError(extractErrorMessage(err));
    }
  };

  return (
    <div className="space-y-6">
      <div className="text-center space-y-2">
        <div className="w-12 h-12 rounded-xl bg-[#EAF2FF] text-[#1677FF] flex items-center justify-center mx-auto">
          <UserRound className="w-6 h-6" />
        </div>
        <h1 className="text-2xl font-semibold text-[#0F172A]">Passenger Sign Up</h1>
        <p className="text-sm text-[#64748B]">Create an account to discover buses and track arrival times</p>
      </div>

      <form onSubmit={handleSubmit(onSubmit)} className="space-y-4">
        <div>
          <label htmlFor="fullName" className="block text-sm font-medium text-[#0F172A] mb-1.5">
            Full Name
          </label>
          <input
            id="fullName"
            type="text"
            placeholder="Ananya Verma"
            {...register('fullName')}
            className="w-full h-11 px-3.5 rounded-lg border border-[#CBD5E1] text-sm focus:border-[#1677FF] focus:outline-none"
          />
          {errors.fullName && <p className="text-xs text-[#DC2626] mt-1">{errors.fullName.message}</p>}
        </div>

        <div>
          <label htmlFor="mobileNumber" className="block text-sm font-medium text-[#0F172A] mb-1.5">
            Mobile Number
          </label>
          <input
            id="mobileNumber"
            type="tel"
            placeholder="9876543210"
            {...register('mobileNumber')}
            className="w-full h-11 px-3.5 rounded-lg border border-[#CBD5E1] text-sm focus:border-[#1677FF] focus:outline-none"
          />
          {errors.mobileNumber && <p className="text-xs text-[#DC2626] mt-1">{errors.mobileNumber.message}</p>}
        </div>

        <div>
          <label htmlFor="password" className="block text-sm font-medium text-[#0F172A] mb-1.5">
            Password
          </label>
          <input
            id="password"
            type="password"
            placeholder="Minimum 8 characters"
            {...register('password')}
            className="w-full h-11 px-3.5 rounded-lg border border-[#CBD5E1] text-sm focus:border-[#1677FF] focus:outline-none"
          />
          {errors.password && <p className="text-xs text-[#DC2626] mt-1">{errors.password.message}</p>}
        </div>

        <div>
          <label htmlFor="confirmPassword" className="block text-sm font-medium text-[#0F172A] mb-1.5">
            Confirm Password
          </label>
          <input
            id="confirmPassword"
            type="password"
            placeholder="Re-enter password"
            {...register('confirmPassword')}
            className="w-full h-11 px-3.5 rounded-lg border border-[#CBD5E1] text-sm focus:border-[#1677FF] focus:outline-none"
          />
          {errors.confirmPassword && <p className="text-xs text-[#DC2626] mt-1">{errors.confirmPassword.message}</p>}
        </div>

        {serverError && (
          <div className="p-3 rounded-lg bg-red-50 border border-red-200 text-xs text-[#DC2626]">{serverError}</div>
        )}

        <button
          type="submit"
          disabled={isSubmitting}
          className="w-full h-11 rounded-lg bg-[#1677FF] hover:bg-[#0958D9] text-white text-sm font-semibold disabled:opacity-60 cursor-pointer"
        >
          {isSubmitting ? 'Creating account...' : 'Sign Up'}
        </button>
      </form>

      <GoogleSignInButton
        role="PASSENGER"
        text="signup_with"
        onSuccess={() => navigate(redirectTarget, { replace: true })}
      />

      <p className="text-center text-sm text-[#64748B]">
        Already have an account?{' '}
        <Link
          to="/passenger/login"
          state={{ from: location.state?.from }}
          className="text-[#1677FF] font-semibold hover:underline"
        >
          Login
        </Link>
      </p>
    </div>
  );
}
