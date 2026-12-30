import type { StudentIdCardConfig } from '@/lib/api/student-id-cards'

export type StudentIdCardFaceData = {
  cardVersion?: number | null
  studentName: string
  admissionNumber: string
  branchName?: string | null
  classSectionName?: string | null
  schoolName: string
  config: StudentIdCardConfig
}

export function StudentIdCardFace({
  card,
  photoUrl,
  schoolLogoUrl,
}: {
  card: StudentIdCardFaceData
  photoUrl?: string
  schoolLogoUrl?: string
}) {
  const initials = card.studentName.split(/\s+/).slice(0, 2).map((part) => part[0]).join('') || '?'

  return (
    <>
      <style>{`
        .id-card-face { width: min(100%, 324px); aspect-ratio: 27 / 17; height: auto; overflow: hidden; border: 1px solid #cbd5e1; border-radius: .13in; position: relative; }
        .id-card-front { padding: .16in; display: grid; grid-template-rows: .48in minmax(0, 1fr); gap: .07in; color: white; }
        .id-card-front-header { display: flex; min-width: 0; align-items: center; gap: .08in; border-bottom: 1px solid rgba(255,255,255,.35); padding-bottom: .05in; }
        .id-card-logo { width: .44in; height: .44in; object-fit: contain; flex: none; border-radius: .06in; background: white; padding: .025in; }
        .id-card-school { min-width: 0; font-size: 8pt; font-weight: 700; line-height: 1.1; }
        .id-card-front-body { min-height: 0; display: grid; grid-template-columns: minmax(0,1fr) 1.02in; align-items: center; gap: .12in; }
        .id-card-photo { width: 1.02in; height: 1.3in; object-fit: cover; object-position: center; border-radius: .06in; background: white; }
        .id-card-name { font-size: 10pt; font-weight: 700; line-height: 1.1; margin: 0 0 .1in; overflow-wrap: anywhere; }
        .id-card-meta { font-size: 6.5pt; line-height: 1.2; margin: .055in 0; overflow-wrap: anywhere; }
      `}</style>
      <div
        className="id-card-face id-card-front relative aspect-[27/17] w-full max-w-[324px] flex-[0_1_324px] overflow-hidden rounded-xl p-4 text-white shadow-sm"
        style={{ backgroundColor: card.config.primaryColor }}
      >
        <div className="id-card-front-header">
          {schoolLogoUrl && <img className="id-card-logo" src={schoolLogoUrl} alt="" />}
          <p className="id-card-school">{card.schoolName}</p>
        </div>
        <div className="id-card-front-body">
          <div className="min-w-0">
            <p className="id-card-name">{card.studentName}</p>
            <p className="id-card-meta">Admission no. <strong>{card.admissionNumber}</strong></p>
            {card.config.showClass && card.classSectionName && <p className="id-card-meta">Class: {card.classSectionName}</p>}
            {card.config.showBranch && card.branchName && <p className="id-card-meta">Campus: {card.branchName}</p>}
            {card.cardVersion != null && <p className="id-card-meta">Student identity card · v{card.cardVersion}</p>}
          </div>
          {photoUrl
            ? <img src={photoUrl} alt={`Photo of ${card.studentName}`} className="id-card-photo" />
            : <div className="id-card-photo flex items-center justify-center text-xl font-bold text-slate-500">{initials}</div>}
        </div>
      </div>
    </>
  )
}
