import { View, Text } from '@react-pdf/renderer'

export interface SectionProps {
  title: string
  color: string
  children: React.ReactNode
  style?: React.ComponentProps<typeof View>['style']
}

export function Section({ title, color, children, style }: SectionProps) {
  return (
    <View style={[{ marginTop: 12 }, style]} wrap={false}>
      <Text style={{ fontSize: 8, fontWeight: 700, letterSpacing: 1, color, textTransform: 'uppercase', marginBottom: 4 }}>{title}</Text>
      {children}
    </View>
  )
}