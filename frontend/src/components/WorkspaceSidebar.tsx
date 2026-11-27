import type { Task, Workspace } from '../api/types';

/** Выбор «Все задачи» (общая доска). */
export const ALL_WORKSPACES = 'all';

interface Props {
  workspaces: Workspace[];
  tasks: Task[];
  /** Код выбранной области или {@link ALL_WORKSPACES}. */
  selected: string;
  onSelect: (code: string) => void;
  onManage: () => void;
}

/** Боковая панель: «Все задачи», рабочие области со счётчиками (★ — область по умолчанию), управление областями. */
export function WorkspaceSidebar({ workspaces, tasks, selected, onSelect, onManage }: Props) {
  const count = (code: string) => tasks.filter((task) => task.workspaceCode === code).length;

  return (
    <nav className="side" aria-label="Рабочие области">
      <h2 className="side__title">Рабочие области</h2>
      <button
        type="button"
        className={`side__item${selected === ALL_WORKSPACES ? ' side__item--sel' : ''}`}
        aria-current={selected === ALL_WORKSPACES ? 'page' : undefined}
        onClick={() => onSelect(ALL_WORKSPACES)}
      >
        <span aria-hidden="true">▦</span>
        <span className="side__name">Все задачи</span>
        <span className="side__count">{tasks.length}</span>
      </button>
      {workspaces.map((workspace) => (
        <button
          key={workspace.id}
          type="button"
          className={`side__item${selected === workspace.code ? ' side__item--sel' : ''}`}
          aria-current={selected === workspace.code ? 'page' : undefined}
          onClick={() => onSelect(workspace.code)}
        >
          {workspace.isDefault ? (
            <span className="side__star" title="Область по умолчанию">
              ★
            </span>
          ) : (
            <span className="side__star side__star--off" aria-hidden="true">
              ☆
            </span>
          )}
          <span className="side__name">
            {workspace.code}
            <small>{workspace.name}</small>
          </span>
          <span className="side__count">{count(workspace.code)}</span>
        </button>
      ))}
      <button type="button" className="side__manage" onClick={onManage}>
        ⚙ Управление областями
      </button>
    </nav>
  );
}
