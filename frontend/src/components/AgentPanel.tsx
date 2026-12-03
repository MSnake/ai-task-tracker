import { useAgentModels, useAgents, useRunAgent, useSetTaskAgent } from '../hooks';
import type { AgentChoice } from '../hooks';
import type { Task } from '../api/types';
import { AgentRunButton } from './AgentRunButton';
import { ModelSelect } from './ModelSelect';
import { useToast } from './Toast';

interface Props {
  task: Task;
}

/** Выбор агента и модели LLM (только для AI-задач) и запуск агента прямо из карточки. */
export function AgentPanel({ task }: Props) {
  const { data } = useAgents();
  const setAgent = useSetTaskAgent(task);
  const runAgent = useRunAgent();
  const notify = useToast();
  const agents = Array.isArray(data) ? data : [];
  const selected = agents.find((agent) => agent.id === task.agent) ?? agents.find((agent) => agent.isDefault);
  const { data: modelsData, isLoading: modelsLoading } = useAgentModels(selected?.id);
  const models = Array.isArray(modelsData) ? modelsData : [];

  // Модель хранится в задаче, только если выбран тот же агент; иначе показывается модель агента по умолчанию.
  const taskModel = task.agent === selected?.id ? task.agentModel : null;
  const defaultModel = models.find((model) => model.isDefault)?.id ?? '';
  const modelValue = taskModel || defaultModel;
  const options = modelValue && !models.some((model) => model.id === modelValue)
    ? [{ id: modelValue, isDefault: false }, ...models]
    : models;

  if (task.aiExecution === false) {
    return null;
  }

  const save = (choice: AgentChoice, failure: string) =>
    setAgent.mutate(choice, {
      onError: (error) => notify(error instanceof Error ? error.message : failure),
    });

  return (
    <span className="agent-panel">
      <select
        aria-label="Агент исполнения"
        className="agent-panel__select"
        value={selected?.id ?? ''}
        disabled={agents.length === 0 || setAgent.isPending}
        // при смене агента модель сбрасывается на модель по умолчанию нового агента
        onChange={(event) => save({ agent: event.target.value, agentModel: '' }, 'Не удалось сохранить агента')}
      >
        {agents.length === 0 && <option value="">Агенты не найдены</option>}
        {agents.map((agent) => (
          <option key={agent.id} value={agent.id}>
            {agent.name}
          </option>
        ))}
      </select>
      <ModelSelect
        value={modelValue}
        models={options}
        emptyLabel={selected ? `Модель выбирает ${selected.name}` : 'Агент не выбран'}
        loading={modelsLoading}
        disabled={!selected || modelsLoading || setAgent.isPending}
        onChange={(model) =>
          save(
            // выбор модели по умолчанию хранится как «не выбрана»: задача следует за настройкой агента
            { agent: selected?.id ?? '', agentModel: model === defaultModel ? '' : model },
            'Не удалось сохранить модель',
          )
        }
      />
      <span className="agent-panel__run">
        <AgentRunButton
          label="Запустить агента"
          size="sm"
          busy={agents.length === 0 || runAgent.isPending || setAgent.isPending}
          onRun={() => runAgent.mutate(task.id)}
        />
      </span>
    </span>
  );
}
