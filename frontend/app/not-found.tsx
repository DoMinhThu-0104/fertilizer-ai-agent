import Link from 'next/link';

export default function NotFound() {
  return (
    <div className="grid min-h-[60vh] place-items-center p-4">
      <div className="card w-full max-w-md space-y-3 p-6 text-center">
        <div className="text-4xl font-bold text-primary">404</div>
        <h2 className="text-lg font-bold">Không tìm thấy trang</h2>
        <p className="text-sm text-muted-fg">Đường dẫn này không tồn tại hoặc đã được di chuyển.</p>
        <div className="pt-2">
          <Link href="/" className="btn btn-primary">Quay về Tổng quan</Link>
        </div>
      </div>
    </div>
  );
}
