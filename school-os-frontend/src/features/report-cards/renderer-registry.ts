import type { ConfigReportCardContext } from './config-report-card-document'
import { LegacyRenderer } from './templates/LegacyRenderer'
import { EditorialAcademicRenderer } from './templates/EditorialAcademicRenderer'
import { NigerianClassicRenderer } from './templates/NigerianClassicRenderer'
import { ClassicNigerianRenderer } from './templates/ClassicNigerianRenderer'
import { EarlyYearsLearningStoryRenderer } from './templates/EarlyYearsLearningStoryRenderer'
import { NurseryEarlyYearsRenderer } from './templates/NurseryEarlyYearsRenderer'
import { MinimalExecutiveRenderer } from './templates/MinimalExecutiveRenderer'
import { PerformanceDashboardRenderer } from './templates/PerformanceDashboardRenderer'
import { ModernRenderer } from './templates/ModernRenderer'
import { PrimaryHolisticRenderer } from './templates/PrimaryHolisticRenderer'
import { SecondaryAcademicRenderer } from './templates/SecondaryAcademicRenderer'

export interface TemplateRenderer {
  (context: ConfigReportCardContext & { templateKey: string }): React.ReactElement
}

const rendererRegistry: Map<string, TemplateRenderer> = new Map([
  ['LEGACY', LegacyRenderer],
  ['MODERN', ModernRenderer],
  ['CLASSIC_NIGERIAN', ClassicNigerianRenderer],
  ['NURSERY_EARLY_YEARS', NurseryEarlyYearsRenderer],
  ['PRIMARY_HOLISTIC', PrimaryHolisticRenderer],
  ['SECONDARY_ACADEMIC', SecondaryAcademicRenderer],
  ['EDITORIAL_ACADEMIC', EditorialAcademicRenderer],
  ['NIGERIAN_CLASSIC', NigerianClassicRenderer],
  ['EARLY_YEARS_LEARNING_STORY', EarlyYearsLearningStoryRenderer],
  ['MINIMAL_EXECUTIVE', MinimalExecutiveRenderer],
  ['PERFORMANCE_DASHBOARD', PerformanceDashboardRenderer],
])

export function getRenderer(templateKey: string): TemplateRenderer {
  return rendererRegistry.get(templateKey) ?? LegacyRenderer
}

export function registerRenderer(templateKey: string, renderer: TemplateRenderer): void {
  rendererRegistry.set(templateKey, renderer)
}

export function getAllTemplateKeys(): string[] {
  return Array.from(rendererRegistry.keys())
}