import listIcon from '../assets/runs-list.svg';

interface Props {
  activeCount: number;
  onClick: () => void;
}

/** Кнопка «Запуски агентов»: значок списка и подпись; открывает страницу запусков, бейдж — число активных запусков. */
export function AgentRunsButton({ activeCount, onClick }: Props) {
  return (
    <button type="button" className="list-btn" aria-label="Запуски агентов" title="Запуски агентов" onClick={onClick}>
      <img src={listIcon} alt="" />
      <span className="list-btn__label">Запуски агентов</span>
      {activeCount > 0 && <span className="list-btn__dot">{activeCount}</span>}
    </button>
  );
}
