export interface Annotation {
  id: string;
  label: string;
  x: number;
  y: number;
  width: number;
  height: number;
}

export function annotationFor(id: string, label: string, box: { x: number; y: number; width: number; height: number }): Annotation {
  return { id, label, ...box };
}
