import { useEffect, useId, useMemo, useRef, useState } from 'react';
import type { KeyboardEvent } from 'react';

import type { AgentModel } from '../api/types';

interface Props {
  /** Идентификатор выбранной модели; пустая строка — модель агента по умолчанию, если она не определена. */
  value: string;
  models: AgentModel[];
  /** Подпись для пустого значения: что выбрано, когда модель не задана и неизвестна. */
  emptyLabel: string;
  loading?: boolean;
  disabled?: boolean;
  onChange: (value: string) => void;
}

interface Item {
  id: string;
  label: string;
  provider: string;
}

/** Провайдер — часть идентификатора до первого «/». */
function providerOf(id: string): string {
  const slash = id.indexOf('/');
  return slash > 0 ? id.slice(0, slash) : '';
}

/**
 * Выпадающий список моделей: ширина списка равна ширине поля выбора, длинные названия обрезаются
 * (полное название — во всплывающей подсказке), модели сгруппированы по провайдерам, есть поиск.
 */
export function ModelSelect({ value, models, emptyLabel, loading = false, disabled = false, onChange }: Props) {
  const [open, setOpen] = useState(false);
  const [query, setQuery] = useState('');
  const [active, setActive] = useState(0);
  const root = useRef<HTMLDivElement>(null);
  const search = useRef<HTMLInputElement>(null);
  const listId = useId();

  const items = useMemo<Item[]>(() => {
    const all: Item[] = models.map((model) => ({
      id: model.id,
      label: model.isDefault ? `${model.id} (по умолчанию)` : model.id,
      provider: providerOf(model.id),
    }));
    // «Не выбрана» предлагается, только когда у агента нет известной модели по умолчанию
    return models.some((model) => model.isDefault) ? all : [{ id: '', label: emptyLabel, provider: '' }, ...all];
  }, [models, emptyLabel]);

  const visible = useMemo(() => {
    const text = query.trim().toLowerCase();
    return text ? items.filter((item) => item.id !== '' && item.id.toLowerCase().includes(text)) : items;
  }, [items, query]);

  const groups = useMemo(() => {
    const map = new Map<string, Item[]>();
    visible.forEach((item) => map.set(item.provider, [...(map.get(item.provider) ?? []), item]));
    return [...map.entries()];
  }, [visible]);

  const current = items.find((item) => item.id === value);
  const buttonLabel = loading ? 'Загрузка моделей…' : (current?.label ?? (value || emptyLabel));

  useEffect(() => {
    if (!open) {
      return undefined;
    }
    const close = (event: MouseEvent) => {
      if (root.current && !root.current.contains(event.target as Node)) {
        setOpen(false);
      }
    };
    document.addEventListener('mousedown', close);
    return () => document.removeEventListener('mousedown', close);
  }, [open]);

  useEffect(() => {
    if (open) {
      search.current?.focus();
    }
  }, [open]);

  const openList = () => {
    setQuery('');
    setActive(Math.max(0, items.findIndex((item) => item.id === value)));
    setOpen(true);
  };

  const choose = (item: Item) => {
    setOpen(false);
    if (item.id !== value) {
      onChange(item.id);
    }
  };

  const onListKey = (event: KeyboardEvent) => {
    if (event.key === 'ArrowDown') {
      event.preventDefault();
      setActive((index) => Math.min(index + 1, visible.length - 1));
    } else if (event.key === 'ArrowUp') {
      event.preventDefault();
      setActive((index) => Math.max(index - 1, 0));
    } else if (event.key === 'Enter') {
      event.preventDefault();
      const item = visible[Math.min(active, visible.length - 1)];
      if (item) {
        choose(item);
      }
    } else if (event.key === 'Escape') {
      event.stopPropagation();
      setOpen(false);
    }
  };

  const activeId = visible[Math.min(active, visible.length - 1)]?.id;

  return (
    <div className="model-select" ref={root}>
      <button
        type="button"
        role="combobox"
        aria-label="Модель LLM"
        aria-haspopup="listbox"
        aria-expanded={open}
        aria-controls={open ? listId : undefined}
        className="model-select__button"
        title={buttonLabel}
        disabled={disabled}
        onClick={() => (open ? setOpen(false) : openList())}
        onKeyDown={(event) => {
          if (!open && (event.key === 'ArrowDown' || event.key === 'ArrowUp')) {
            event.preventDefault();
            openList();
          }
        }}
      >
        <span className="model-select__value">{buttonLabel}</span>
        <span className="model-select__arrow" aria-hidden="true">
          ▾
        </span>
      </button>
      {open && (
        <div className="model-select__popup">
          <input
            ref={search}
            type="search"
            className="model-select__search"
            aria-label="Поиск модели"
            placeholder="Поиск модели"
            value={query}
            onChange={(event) => {
              setQuery(event.target.value);
              setActive(0);
            }}
            onKeyDown={onListKey}
          />
          <div className="model-select__list" role="listbox" id={listId} aria-label="Модели LLM">
            {visible.length === 0 && <div className="model-select__empty">Ничего не найдено</div>}
            {groups.map(([provider, group]) => (
              <div key={provider} role="group" aria-label={provider || undefined}>
                {provider && <div className="model-select__group">{provider}</div>}
                {group.map((item) => (
                  <div
                    key={item.id || 'empty'}
                    role="option"
                    aria-selected={item.id === value}
                    className={`model-select__option${item.id === activeId ? ' model-select__option--active' : ''}`}
                    title={item.label}
                    onMouseEnter={() => setActive(visible.indexOf(item))}
                    onClick={() => choose(item)}
                  >
                    {item.label}
                  </div>
                ))}
              </div>
            ))}
          </div>
        </div>
      )}
    </div>
  );
}
