import type { Task } from '../api/types';
import defaultIcon from '../assets/default-task-icon.svg';

type IconSource = Pick<Task, 'iconType' | 'iconEmoji' | 'iconUrl'>;

interface Props {
  task: IconSource;
  size?: 'md' | 'lg';
}

/** Иконка задачи в круге: картинка по умолчанию, эмодзи или загруженное изображение. */
export function TaskIcon({ task, size = 'md' }: Props) {
  let content;
  if (task.iconType === 'EMOJI' && task.iconEmoji) {
    content = (
      <span className="task-icon__emoji" aria-hidden="true">
        {task.iconEmoji}
      </span>
    );
  } else if (task.iconType === 'IMAGE' && task.iconUrl) {
    content = <img className="task-icon__img" src={task.iconUrl} alt="" />;
  } else {
    content = <img className="task-icon__img" src={defaultIcon} alt="" />;
  }
  return (
    <span className={`task-icon task-icon--${size}`} data-testid="task-icon">
      {content}
    </span>
  );
}
