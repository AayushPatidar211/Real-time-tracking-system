import { zodResolver } from '@hookform/resolvers/zod';
import { BusFront } from 'lucide-react';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { useNavigate } from 'react-router-dom';
import { z } from 'zod';
import { useAuth } from '../../hooks/useAuth';
import { extractErrorMessage } from '../../services/api';
import { busService } from '../../services/busService';

const schema = z.object({
  busName: z.string().min(2, 'Bus name must be at least 2 characters').max(120),
  registrationNumber: z
    .string()
    .transform((v) => v.trim().toUpperCase().replace(/[\s-]+/g, ''))
    .refine(
      (v) => /^[A-Z]{2}[0-9]{1,2}[A-Z]{0,3}[0-9]{4}$/.test(v) || /^[0-9]{2}BH[0-9]{4}[A-Z]{1,2}$/.test(v),
      'Enter a valid Indian registration number (e.g., MP09AB1234 or 22BH1234AB)'
    ),
});

export function AddBus() {
  const { user } = useAuth();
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
      await busService.createBus(values);
      navigate('/driver/buses');
    } catch (err) {
      setServerError(extractErrorMessage(err));
    }
  };

  return (
    <div className="max-w-xl space-y-6">
      <div>
        <h1 className="text-2xl font-semibold text-[#0F172A]">Register New Bus</h1>
        <p className="text-sm text-[#64748B]">Add a public or private transport bus to your driver account.</p>
      </div>

      <form onSubmit={handleSubmit(onSubmit)} className="bg-white border border-[#E2E8F0] rounded-xl p-6 space-y-4">
        <div className="flex items-center gap-3 pb-3 border-b border-[#E2E8F0]">
          <div className="w-10 h-10 rounded-lg bg-[#EAF2FF] text-[#1677FF] flex items-center justify-center">
            <BusFront className="w-5 h-5" />
          </div>
          <div>
            <p className="text-sm font-semibold text-[#0F172A]">Bus Details</p>
            <p className="text-xs text-[#64748B]">Registration format is validated; ownership remains unverified.</p>
          </div>
        </div>

        <div>
          <label className="block text-sm font-medium text-[#0F172A] mb-1.5">Driver Name</label>
          <input
            type="text"
            value={user?.fullName || ''}
            readOnly
            className="w-full h-11 px-3.5 rounded-lg border border-[#E2E8F0] bg-slate-50 text-sm text-[#64748B]"
          />
        </div>

        <div>
          <label htmlFor="busName" className="block text-sm font-medium text-[#0F172A] mb-1.5">
            Bus Name / Service Label
          </label>
          <input
            id="busName"
            type="text"
            placeholder="Malwa Express AC"
            {...register('busName')}
            className="w-full h-11 px-3.5 rounded-lg border border-[#CBD5E1] text-sm focus:border-[#1677FF] focus:outline-none"
          />
          {errors.busName && <p className="text-xs text-[#DC2626] mt-1">{errors.busName.message}</p>}
        </div>

        <div>
          <label htmlFor="registrationNumber" className="block text-sm font-medium text-[#0F172A] mb-1.5">
            Registration Number
          </label>
          <input
            id="registrationNumber"
            type="text"
            placeholder="MP09AB1234"
            {...register('registrationNumber')}
            className="w-full h-11 px-3.5 rounded-lg border border-[#CBD5E1] text-sm uppercase focus:border-[#1677FF] focus:outline-none"
          />
          {errors.registrationNumber && (
            <p className="text-xs text-[#DC2626] mt-1">{errors.registrationNumber.message}</p>
          )}
        </div>

        {serverError && (
          <div className="p-3 rounded-lg bg-red-50 border border-red-200 text-xs text-[#DC2626]">{serverError}</div>
        )}

        <div className="flex items-center gap-3 pt-2">
          <button
            type="submit"
            disabled={isSubmitting}
            className="px-6 h-11 rounded-lg bg-[#1677FF] hover:bg-[#0958D9] text-white text-sm font-semibold disabled:opacity-60 cursor-pointer"
          >
            {isSubmitting ? 'Saving Bus...' : 'Save Bus'}
          </button>
          <button
            type="button"
            onClick={() => navigate('/driver/buses')}
            className="px-5 h-11 rounded-lg border border-[#CBD5E1] text-sm font-semibold text-[#0F172A] cursor-pointer"
          >
            Cancel
          </button>
        </div>
      </form>
    </div>
  );
}
