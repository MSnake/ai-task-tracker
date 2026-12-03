interface Props {
  aiCheck?: boolean | null;
}

/** Метка проверки результата: «AI-Review» — проверяет AI-Reviewer, «Manual Check» — проверяет человек. */
export function ReviewBadge({ aiCheck }: Props) {
  const ai = aiCheck === true;
  return (
    <span className={`review-badge ${ai ? 'review-badge--ai' : 'review-badge--manual'}`}>
      {ai ? 'AI-Review' : 'Manual Check'}
    </span>
  );
}
