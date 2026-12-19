'use client';
import { Bar, BarChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis, Legend } from 'recharts';
import { week } from '@/lib/mock';
export function WeekChart() {
  return (<div className="h-64"><ResponsiveContainer><BarChart data={week}><CartesianGrid strokeDasharray="3 3" vertical={false} /><XAxis dataKey="d" /><YAxis width={32} /><Tooltip /><Legend />
    <Bar dataKey="auto" name="Bot tự trả lời" stackId="a" fill="#16a34a" /><Bar dataKey="human" name="Chuyển người" stackId="a" fill="#d97706" radius={[4, 4, 0, 0]} /></BarChart></ResponsiveContainer></div>);
}
