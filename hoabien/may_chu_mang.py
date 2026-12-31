"""Máy chủ HoaBien để backend trên mạng gọi vào (Messenger dùng mô hình tự train, không dùng Gemini).

Khác với lệnh web chạy trên máy:
  - Chỉ mở một công cụ tu_van. Không có công cụ quản trị, đổi giá hay xem tin nhắn.
  - Mọi lời gọi /mcp phải kèm khóa trong biến môi trường HOABIEN_KEY. Thiếu khóa thì chương trình không chạy.
Chạy:  python may_chu_mang.py        (cổng lấy từ biến PORT, mặc định 8020)
"""
import hmac
import os
import sys
import threading

import hoabien_tu_van as H


def tao_ung_dung(khoa, file_db=None):
    from mcp.server import MCPServer
    from starlette.responses import JSONResponse
    if len(khoa) < 24:
        sys.exit("Chưa đặt HOABIEN_KEY, hoặc khóa ngắn hơn 24 ký tự.")
    tl = H.TroLy("viet", file_db=file_db or H.FILE_DB)
    luot = threading.Lock()  # trả lời lần lượt, để hai tin cùng lúc không lẫn ngữ cảnh
    may_chu = MCPServer("hoabien-tu-van", log_level="WARNING")

    @may_chu.tool()
    def tu_van(cau_hoi: str, phien: str) -> dict:
        """Trả lời một tin nhắn của khách trong cuộc trò chuyện phien."""
        with luot:
            return tl.tra_loi(phien, cau_hoi)

    trong = may_chu.streamable_http_app(host="0.0.0.0", stateless_http=True, json_response=True,
                                        max_request_body_size=65536)
    dung = ("Bearer " + khoa).encode()

    async def ung_dung(scope, receive, send):
        if scope["type"] == "http":
            if scope["path"] == "/song":  # để Render biết máy chủ còn chạy
                return await JSONResponse({"trang_thai": "UP"})(scope, receive, send)
            gui = dict(scope["headers"]).get(b"authorization", b"")
            if not hmac.compare_digest(gui, dung):
                return await JSONResponse({"loi": "sai khoa"}, status_code=401)(scope, receive, send)
        await trong(scope, receive, send)

    return ung_dung


if __name__ == "__main__":
    import uvicorn
    uvicorn.run(tao_ung_dung(os.environ.get("HOABIEN_KEY", "").strip()), host="0.0.0.0",
                port=int(os.environ.get("PORT", "8020")), access_log=False, log_level="warning")
