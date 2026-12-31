import { useQuery } from '@tanstack/react-query'
import { api } from '@/lib/api/client'
import { Card, Skeleton } from '@/components/ui/primitives'

interface HostelOperationalReport {
  reportDate: string
  totalBuildings: number
  totalBeds: number
  occupiedBeds: number
  reservedBeds: number
  availableBeds: number
  allocationsByStatus: Record<string, number>
  rollCallSessionsByStatus: Record<string, number>
  mealEventsRecordedOnDate: number
  buildings: Array<{ buildingId: string; name: string; code: string; totalBeds: number; occupiedBeds: number; availableBeds: number; maintenanceBeds: number }>
}

interface TransportOperationalReport {
  totalProviders: number
  vehiclesByStatus: Record<string, number>
  activeStaffProfiles: number
  activeStaffAssignments: number
  allocationsByStatus: Record<string, number>
  registeredGpsDevices: number
  routes: Array<{ routeId: string; code: string; name: string; seatCapacity: number; approvedAm: number; approvedPm: number; pendingRequests: number }>
}

export function HostelReportsPanel({ branchId }: { branchId: string }) {
  const q = useQuery({
    queryKey: ['hostel', 'reports', 'operational-summary', branchId],
    queryFn: async () => (await api.get<HostelOperationalReport>('/hostel/reports/operational-summary')).data,
  })
  if (q.isLoading) return <Skeleton className="h-32" />
  if (!q.data) return null
  const r = q.data
  return (
    <div className="space-y-4">
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <Card className="p-4"><p className="text-xs text-ink-3">Occupied / Total beds</p><p className="mt-1 text-xl font-semibold text-ink">{r.occupiedBeds} / {r.totalBeds}</p></Card>
        <Card className="p-4"><p className="text-xs text-ink-3">Available beds</p><p className="mt-1 text-xl font-semibold text-ink">{r.availableBeds}</p></Card>
        <Card className="p-4"><p className="text-xs text-ink-3">Reserved beds</p><p className="mt-1 text-xl font-semibold text-ink">{r.reservedBeds}</p></Card>
        <Card className="p-4"><p className="text-xs text-ink-3">Meal events today</p><p className="mt-1 text-xl font-semibold text-ink">{r.mealEventsRecordedOnDate}</p></Card>
      </div>
      <Card className="p-4 text-xs text-ink-3">
        Residential operational report only ({r.reportDate}). Separate from academic attendance and Gate movement; excludes restricted welfare, safeguarding, and dietary records.
      </Card>
    </div>
  )
}

export function TransportReportsPanel({ branchId }: { branchId: string }) {
  const q = useQuery({
    queryKey: ['transport', 'reports', 'operational-summary', branchId],
    queryFn: async () => (await api.get<TransportOperationalReport>('/transport/reports/operational-summary')).data,
  })
  if (q.isLoading) return <Skeleton className="h-32" />
  if (!q.data) return null
  const r = q.data
  return (
    <div className="space-y-4">
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <Card className="p-4"><p className="text-xs text-ink-3">Providers</p><p className="mt-1 text-xl font-semibold text-ink">{r.totalProviders}</p></Card>
        <Card className="p-4"><p className="text-xs text-ink-3">Active staff profiles</p><p className="mt-1 text-xl font-semibold text-ink">{r.activeStaffProfiles}</p></Card>
        <Card className="p-4"><p className="text-xs text-ink-3">Active staff assignments</p><p className="mt-1 text-xl font-semibold text-ink">{r.activeStaffAssignments}</p></Card>
        <Card className="p-4"><p className="text-xs text-ink-3">Registered GPS devices</p><p className="mt-1 text-xl font-semibold text-ink">{r.registeredGpsDevices}</p></Card>
      </div>
      <Card className="space-y-2 p-4">
        <h3 className="text-sm font-semibold text-ink">Route capacity utilization</h3>
        <div className="divide-y divide-line text-sm">
          {r.routes.map((rt) => (
            <div key={rt.routeId} className="flex flex-wrap items-center justify-between gap-2 py-2">
              <span className="font-medium text-ink">{rt.name} ({rt.code})</span>
              <span className="text-xs text-ink-3">AM: {rt.approvedAm}/{rt.seatCapacity} · PM: {rt.approvedPm}/{rt.seatCapacity} · Pending: {rt.pendingRequests}</span>
            </div>
          ))}
        </div>
      </Card>
      <Card className="p-4 text-xs text-ink-3">
        Transportation operational report only. Excludes staff credential documents, GPS telemetry history (D10), Finance pricing (D9), and academic/Gate attendance.
      </Card>
    </div>
  )
}
