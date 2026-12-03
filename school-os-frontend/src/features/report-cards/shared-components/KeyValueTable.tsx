import { View, Text } from '@react-pdf/renderer'

const INK = '#0B1F1C'
const LINE = '#d9dde4'
const SOFT = '#F4FAF9'

export interface KeyValueTableProps {
  rows: { label: string; value: string }[]
  color: string
}

export function KeyValueTable({ rows, color }: KeyValueTableProps) {
  return (
    <View style={{ borderWidth: 0.75, borderColor: LINE, borderRadius: 3 }}>
      {rows.map((r, i) => (
        <View key={r.label} style={{ flexDirection: 'row', backgroundColor: i % 2 ? SOFT : '#fff', paddingVertical: 3.5, paddingHorizontal: 6 }}>
          <Text style={{ flex: 1.4, color: INK }}>{r.label}</Text>
          <Text style={{ flex: 1, fontWeight: 600, color, textAlign: 'right' }}>{r.value}</Text>
        </View>
      ))}
    </View>
  )
}