import { useAgents, useRunAgent, useSetTaskAgent } from '../hooks';
import type { Task } from '../api/types';
import { AgentRunButton } from './AgentRunButton';
import { useToast } from './Toast';

interface Props {
  task: Task;
}

/** Выбор агента исполнения (только для AI-задач) и запуск агента прямо из карточки. */
export function AgentPanel({ task }: Props) {
  const { data } = useAgents();
  const setAgent = useSetTaskAgent(task);
  const runAgent = useRunAgent();
  const notify = useToast();
  const agents = Array.isArray(data) ? data : [];
  const selected = agents.find((agent) => agent.id === task.agent) ?? agents.find((agent) => agent.isDefault);

  if (task.manual) {
    return null;
  }

  return (
    <span className="agent-panel">
      <select
        aria-label="Агент исполнения"
        className="agent-panel__select"
        value={selected?.id ?? ''}
        disabled={agents.length === 0 || setAgent.isPending}
        onChange={(event) =>
          setAgent.mutate(event.target.value, {
            onError: (error) => notify(error instanceof Error ? error.message : 'Не удалось сохранить агента'),
          })
        }
      >
        {agents.length === 0 && <option value="">Агенты не найдены</option>}
        {agents.map((agent) => (
          <option key={agent.id} value={agent.id}>
            {agent.name}
          </option>
        ))}
      </select>
      <AgentRunButton
        label="Запустить агента"
        size="sm"
        busy={agents.length === 0 || runAgent.isPending || setAgent.isPending}
        onRun={() => runAgent.mutate(task.id)}
      />
    </span>
  );
}
