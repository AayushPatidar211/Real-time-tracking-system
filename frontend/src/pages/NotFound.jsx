import { Link } from 'react-router-dom';

export function NotFound() {
  return (
    <div className="min-h-screen bg-[#F5F7FA] flex items-center justify-center p-4">
      <div className="bg-white border border-[#E2E8F0] rounded-xl p-8 max-w-md w-full text-center space-y-4">
        <p className="text-4xl font-semibold text-[#1677FF]">404</p>
        <h1 className="text-xl font-semibold text-[#0F172A]">Page Not Found</h1>
        <p className="text-sm text-[#64748B]">
          The page you requested could not be found or has been moved.
        </p>
        <Link
          to="/"
          className="inline-flex items-center justify-center px-5 h-11 rounded-lg bg-[#1677FF] hover:bg-[#0958D9] text-white text-sm font-semibold"
        >
          Return Home
        </Link>
      </div>
    </div>
  );
}
