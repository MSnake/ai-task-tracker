import { useEffect } from 'react';

import type { Workspace } from '../api/types';
import { useSaveTask, useWorkspaces } from '../hooks';
import { TaskForm } from './TaskForm';
import type { TaskFormValues } from './TaskForm';
import { useToast } from './Toast';

interface Props {
  /** Область выбранной доски; пусто на общей доске «Все задачи» — тогда область выбирается в форме. */
  workspace?: Workspace;
  onClose: () => void;
}

/** Окно создания задачи; новая задача попадает в Backlog выбранной рабочей области. */
export function CreateTaskModal({ workspace, onClose }: Props) {
  const save = useSaveTask();
  const { data: workspaces } = useWorkspaces();
  const notify = useToast();

  useEffect(() => {
    const onKey = (event: KeyboardEvent) => event.key === 'Escape' && onClose();
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [onClose]);

  const title = workspace ? `Новая задача в ${workspace.code}` : 'Новая задача';

  const handleSubmit = (values: TaskFormValues) => {
    save.mutate(
      {
        input: {
          title: values.title,
          description: values.description,
          dueDate: values.dueDate,
          aiExecution: values.aiExecution,
          aiCheck: values.aiCheck,
          workspaceId: values.workspaceId,
          solution: values.solution,
        },
        icon: values.icon,
      },
      {
        onSuccess: onClose,
        onError: (error) => notify(error instanceof Error ? error.message : 'Не удалось создать задачу'),
      },
    );
  };

  return (
    <div className="overlay" role="presentation" onMouseDown={(event) => event.target === event.currentTarget && onClose()}>
      <div className="dialog" role="dialog" aria-modal="true" aria-label={title}>
        <h2 className="dialog__title">{title}</h2>
        <TaskForm
          fixedWorkspace={workspace}
          workspaces={workspace ? undefined : workspaces}
          busy={save.isPending}
          onSubmit={handleSubmit}
          onCancel={onClose}
        />
      </div>
    </div>
  );
}
