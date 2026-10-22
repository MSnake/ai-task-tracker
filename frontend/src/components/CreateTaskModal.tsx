import { useEffect } from 'react';

import { useSaveTask } from '../hooks';
import { TaskForm } from './TaskForm';
import type { TaskFormValues } from './TaskForm';
import { useToast } from './Toast';

interface Props {
  onClose: () => void;
}

/** Окно создания задачи; новая задача попадает в Backlog. */
export function CreateTaskModal({ onClose }: Props) {
  const save = useSaveTask();
  const notify = useToast();

  useEffect(() => {
    const onKey = (event: KeyboardEvent) => event.key === 'Escape' && onClose();
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [onClose]);

  const handleSubmit = (values: TaskFormValues) => {
    save.mutate(
      {
        input: {
          title: values.title,
          description: values.description,
          dueDate: values.dueDate,
          manual: values.manual,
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
      <div className="dialog" role="dialog" aria-modal="true" aria-label="Новая задача">
        <h2 className="dialog__title">Новая задача</h2>
        <TaskForm busy={save.isPending} onSubmit={handleSubmit} onCancel={onClose} />
      </div>
    </div>
  );
}
