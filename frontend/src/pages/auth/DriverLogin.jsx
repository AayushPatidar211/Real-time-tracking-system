import { zodResolver } from '@hookform/resolvers/zod';
import { BusFront } from 'lucide-react';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { Link, useNavigate } from 'react-router-dom';
import { z } from 'zod';
import { GoogleSignInButton } from '../../components/auth/GoogleSignInButton';
import { useAuth } from '../../hooks/useAuth';
import { extractErrorMessage } from '../../services/api';

const schema = z.object({
  mobileNumber: z.string().regex(/^(\+91|91|0)?[6-9]\d{9}$/, 'Enter a valid 10-digit Indian mobile number'),
  password: z.string().min(1, 'Password is required'),
});

export function DriverLogin() {
  const { login } = useAuth();
  const navigate = useNavigate();
  const [serverError, setServerError] = useState(null);

  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm({ resolver: zodResolver(schema) });

  const onSubmit = async (values) => {
    setServerError(null);
    try {
      await login({ ...values, role: 'DRIVER' });
      navigate('/driver/dashboard');
    } catch (err) {
      setServerError(extractErrorMessage(err));
    }
  };

  return (
    <div className="space-y-6">
      <div className="text-center space-y-2">
        <div className="w-12 h-12 rounded-xl bg-[#EAF2FF] text-[#1677FF] flex items-center justify-center mx-auto">
          <BusFront className="w-6 h-6" />
        </div>
        <h1 className="text-2xl font-semibold text-[#0F172A]">Driver Login</h1>
        <p className="text-sm text-[#64748B]">Sign in to manage buses, routes, and live trips</p>
      </div>

      <form onSubmit={handleSubmit(onSubmit)} className="space-y-4">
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
            placeholder="Enter password"
            {...register('password')}
            className="w-full h-11 px-3.5 rounded-lg border border-[#CBD5E1] text-sm focus:border-[#1677FF] focus:outline-none"
          />
          {errors.password && <p className="text-xs text-[#DC2626] mt-1">{errors.password.message}</p>}
        </div>

        {serverError && (
          <div className="p-3 rounded-lg bg-red-50 border border-red-200 text-xs text-[#DC2626]">{serverError}</div>
        )}

        <button
          type="submit"
          disabled={isSubmitting}
          className="w-full h-11 rounded-lg bg-[#1677FF] hover:bg-[#0958D9] text-white text-sm font-semibold disabled:opacity-60 cursor-pointer"
        >
          {isSubmitting ? 'Signing in...' : 'Login'}
        </button>
      </form>

      <GoogleSignInButton
        role="DRIVER"
        text="signin_with"
        onSuccess={() => navigate('/driver/dashboard')}
      />

      <p className="text-center text-sm text-[#64748B]">
        New driver?{' '}
        <Link to="/driver/signup" className="text-[#1677FF] font-semibold hover:underline">
          Sign Up
        </Link>
      </p>
    </div>
  );
}
