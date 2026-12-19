'use client';
import { Bar, BarChart, CartesianGrid, Cell, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';

export type OrderStatusCounts = { MOI: number; DANG_GIAO: number; DA_GIAO: number; HUY: number };

export const ORDER_STATUS_LABEL: Record<keyof OrderStatusCounts, string> = { MOI: 'Mới', DANG_GIAO: 'Đang giao', DA_GIAO: 'Đã giao', HUY: 'Đã hủy' };
const COLOR: Record<keyof OrderStatusCounts, string> = { MOI: '#2563eb', DANG_GIAO: '#d97706', DA_GIAO: '#16a34a', HUY: '#9ca3af' };

/** Biểu đồ cột số đơn theo trạng thái; số liệu lấy từ /api/stats. */
export function OrderStatusChart({ counts }: { counts: OrderStatusCounts }) {
  const data = (Object.keys(ORDER_STATUS_LABEL) as (keyof OrderStatusCounts)[]).map(k => ({ k, name: ORDER_STATUS_LABEL[k], n: counts[k] ?? 0 }));
  return (<div className="h-64"><ResponsiveContainer><BarChart data={data}><CartesianGrid strokeDasharray="3 3" vertical={false} /><XAxis dataKey="name" /><YAxis width={32} allowDecimals={false} /><Tooltip />
    <Bar dataKey="n" name="Số đơn" radius={[4, 4, 0, 0]}>{data.map(d => <Cell key={d.k} fill={COLOR[d.k]} />)}</Bar></BarChart></ResponsiveContainer></div>);
}
