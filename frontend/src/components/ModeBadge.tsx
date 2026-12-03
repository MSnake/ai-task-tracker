import aiBadge from '../assets/badge-ai.svg';
import manualBadge from '../assets/badge-manual.svg';

interface Props {
  aiExecution?: boolean | null;
}

/** Метка исполнителя: голова человека — ручное исполнение (агенты не берут), голова робота — AI. */
export function ModeBadge({ aiExecution }: Props) {
  const manual = aiExecution === false;
  const label = manual ? 'Ручное исполнение' : 'AI';
  return (
    <img
      className={`mode-badge ${manual ? 'mode-badge--manual' : 'mode-badge--ai'}`}
      src={manual ? manualBadge : aiBadge}
      alt={label}
      title={manual ? 'Ручное исполнение: агенты не берут задачу в работу' : 'AI исполнение: задачу может взять агент'}
    />
  );
}
