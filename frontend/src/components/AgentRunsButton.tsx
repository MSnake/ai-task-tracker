import listIcon from '../assets/runs-list.svg';

interface Props {
  activeCount: number;
  onClick: () => void;
}

/** Кнопка со значком списка: открывает страницу запусков агентов; бейдж — число активных запусков. */
export function AgentRunsButton({ activeCount, onClick }: Props) {
  return (
    <button type="button" className="list-btn" aria-label="Запуски агентов" title="Запуски агентов" onClick={onClick}>
      <img src={listIcon} alt="" />
      {activeCount > 0 && <span className="list-btn__dot">{activeCount}</span>}
    </button>
  );
}
