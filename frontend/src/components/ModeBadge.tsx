import aiBadge from '../assets/badge-ai.svg';
import manualBadge from '../assets/badge-manual.svg';

interface Props {
  manual?: boolean | null;
}

/** Метка исполнителя: голова человека — Manual (агенты не берут), голова робота — AI. */
export function ModeBadge({ manual }: Props) {
  const label = manual ? 'Manual' : 'AI';
  return (
    <img
      className={`mode-badge ${manual ? 'mode-badge--manual' : 'mode-badge--ai'}`}
      src={manual ? manualBadge : aiBadge}
      alt={label}
      title={manual ? 'Manual: агенты не берут задачу в работу' : 'AI: задачу может взять агент'}
    />
  );
}
