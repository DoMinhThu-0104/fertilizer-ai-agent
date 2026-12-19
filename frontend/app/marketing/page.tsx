import { Title, Pain, Badge } from '@/components/ui';
export default function Page() {
  return (<>
    <Title t="Chiến dịch tin nhắn" s="Bot soạn nội dung theo mùa vụ. Người duyệt trước khi gửi, và chỉ gửi cho người còn trong quy định của Meta." right={<button className="btn btn-primary">Tạo chiến dịch</button>} />
    <Pain basis="hypothesis" evidence="Quy tắc 24 giờ lấy từ chính sách Messenger Platform; chưa thử gửi thật.">Gửi hàng loạt dễ bị Meta khóa trang. Mỗi chiến dịch hiện số người đủ điều kiện và số người bị loại, kèm lý do.</Pain>
    <article className="card p-4">
      <div className="flex flex-wrap items-center gap-2"><b>Nhắc mua phân vụ Đông Xuân</b><Badge c="amber">Chờ duyệt</Badge></div>
      <p className="mt-3 rounded-lg bg-muted p-3 text-sm">Chào anh/chị, vụ Đông Xuân sắp tới. NPK 16-16-8 đang còn hàng, giá hiện tại xem trong tin nhắn trả lời. Cần tư vấn liều bón, nhắn lại cho em nhé.</p>
      <div className="mt-3 grid grid-cols-3 gap-3 text-center"><div className="rounded-lg bg-primary/10 p-3"><div className="text-2xl font-bold text-primary">1.240 (mẫu)</div><div className="text-xs text-muted-fg">Đủ điều kiện</div></div><div className="rounded-lg bg-danger/10 p-3"><div className="text-2xl font-bold text-danger">318 (mẫu)</div><div className="text-xs text-muted-fg">Loại: quá 24 giờ, chưa đồng ý</div></div><div className="rounded-lg bg-muted p-3"><div className="text-2xl font-bold">—</div><div className="text-xs text-muted-fg">Tỷ lệ phản hồi: chưa có số đo</div></div></div>
      <p className="mt-3 text-xs text-muted-fg">Số liệu mẫu. Quy tắc 24 giờ lấy từ chính sách Messenger Platform và sẽ do backend kiểm tra khi gửi.</p>
    </article></>);
}
