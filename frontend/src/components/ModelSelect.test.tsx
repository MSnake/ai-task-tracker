import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { vi } from 'vitest';

import type { AgentModel } from '../api/types';
import { ModelSelect } from './ModelSelect';

const MODELS: AgentModel[] = [
  { id: 'openai/gpt-4o-mini', isDefault: false },
  { id: 'openrouter/anthropic/claude-sonnet-5.5', isDefault: true },
  { id: 'openrouter/deepseek/deepseek-pro', isDefault: false },
];

function setup(props: Partial<React.ComponentProps<typeof ModelSelect>> = {}) {
  const onChange = vi.fn();
  render(
    <ModelSelect
      value="openrouter/anthropic/claude-sonnet-5.5"
      models={MODELS}
      emptyLabel="Модель выбирает pi"
      onChange={onChange}
      {...props}
    />,
  );
  return onChange;
}

describe('ModelSelect', () => {
  it('закрыт: показывает выбранную модель, список скрыт', () => {
    setup();

    expect(screen.getByRole('combobox', { name: 'Модель LLM' })).toHaveTextContent(
      'openrouter/anthropic/claude-sonnet-5.5 (по умолчанию)',
    );
    expect(screen.queryByRole('listbox')).not.toBeInTheDocument();
  });

  it('открытый список сгруппирован по провайдерам, выбор вызывает onChange и закрывает список', async () => {
    const onChange = setup();

    await userEvent.click(screen.getByRole('combobox', { name: 'Модель LLM' }));
    expect(screen.getByRole('group', { name: 'openai' })).toBeInTheDocument();
    expect(screen.getByRole('group', { name: 'openrouter' })).toBeInTheDocument();
    await userEvent.click(screen.getByRole('option', { name: 'openai/gpt-4o-mini' }));

    expect(onChange).toHaveBeenCalledWith('openai/gpt-4o-mini');
    expect(screen.queryByRole('listbox')).not.toBeInTheDocument();
  });

  it('повторный выбор текущей модели onChange не вызывает', async () => {
    const onChange = setup();

    await userEvent.click(screen.getByRole('combobox', { name: 'Модель LLM' }));
    await userEvent.click(screen.getByRole('option', { name: /claude-sonnet-5.5/ }));

    expect(onChange).not.toHaveBeenCalled();
  });

  it('поиск фильтрует список, пустой результат — подсказка', async () => {
    setup();

    await userEvent.click(screen.getByRole('combobox', { name: 'Модель LLM' }));
    await userEvent.type(screen.getByRole('searchbox', { name: 'Поиск модели' }), 'deepseek');
    expect(screen.getAllByRole('option')).toHaveLength(1);

    await userEvent.clear(screen.getByRole('searchbox', { name: 'Поиск модели' }));
    await userEvent.type(screen.getByRole('searchbox', { name: 'Поиск модели' }), 'нет такой');
    expect(screen.getByText('Ничего не найдено')).toBeInTheDocument();
  });

  it('клавиатура: стрелки и Enter выбирают модель, Escape закрывает список', async () => {
    const onChange = setup({ value: 'openai/gpt-4o-mini' });

    await userEvent.click(screen.getByRole('combobox', { name: 'Модель LLM' }));
    await userEvent.keyboard('{ArrowDown}{Enter}');
    expect(onChange).toHaveBeenCalledWith('openrouter/anthropic/claude-sonnet-5.5');

    await userEvent.click(screen.getByRole('combobox', { name: 'Модель LLM' }));
    await userEvent.keyboard('{Escape}');
    expect(screen.queryByRole('listbox')).not.toBeInTheDocument();
  });

  it('клик вне списка закрывает его', async () => {
    setup();

    await userEvent.click(screen.getByRole('combobox', { name: 'Модель LLM' }));
    expect(screen.getByRole('listbox')).toBeInTheDocument();
    await userEvent.click(document.body);

    expect(screen.queryByRole('listbox')).not.toBeInTheDocument();
  });

  it('без модели по умолчанию первым пунктом идёт пояснение, кто выбирает модель', async () => {
    const onChange = setup({ value: '', models: [{ id: 'gpt-5', isDefault: false }] });

    expect(screen.getByRole('combobox', { name: 'Модель LLM' })).toHaveTextContent('Модель выбирает pi');
    await userEvent.click(screen.getByRole('combobox', { name: 'Модель LLM' }));
    expect(screen.getAllByRole('option').map((option) => option.textContent)).toEqual(['Модель выбирает pi', 'gpt-5']);
    await userEvent.click(screen.getByRole('option', { name: 'gpt-5' }));
    expect(onChange).toHaveBeenCalledWith('gpt-5');
  });

  it('загрузка и disabled: список не открывается', async () => {
    setup({ loading: true, disabled: true });

    const combobox = screen.getByRole('combobox', { name: 'Модель LLM' });
    expect(combobox).toHaveTextContent('Загрузка моделей…');
    expect(combobox).toBeDisabled();
  });
});
