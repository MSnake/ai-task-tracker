import { useSetAiCheck } from '../hooks';
import type { Task } from '../api/types';
import { useToast } from './Toast';

interface Props {
  task: Task;
}

/** Галочка «AI-Review» в карточке задачи: результат проверяет AI-Reviewer; сохраняется сразу. */
export function AiReviewToggle({ task }: Props) {
  const setAiCheck = useSetAiCheck(task);
  const notify = useToast();

  return (
    <label className="ai-review-toggle">
      <input
        type="checkbox"
        checked={task.aiCheck === true}
        disabled={setAiCheck.isPending}
        onChange={(event) =>
          setAiCheck.mutate(event.target.checked, {
            onError: (error) => notify(error instanceof Error ? error.message : 'Не удалось сохранить AI-Review'),
          })
        }
      />
      <span>AI-Review</span>
    </label>
  );
}
