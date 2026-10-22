import { useRef, useState } from 'react';
import type { FormEvent } from 'react';

import type { Artifact } from '../api/types';
import { ConfirmDialog } from './ConfirmDialog';

export const MAX_ARTIFACT_BYTES = 10 * 1024 * 1024;
export const ARTIFACT_EXTENSIONS = [
  'txt', 'md', 'json', 'csv', 'xml', 'yaml', 'yml', 'log', 'pdf', 'doc', 'docx', 'xls', 'xlsx', 'ppt', 'pptx',
  'odt', 'ods', 'rtf', 'zip', 'jpg', 'jpeg', 'png', 'gif', 'webp', 'bmp', 'svg',
];

interface Props {
  artifacts: Artifact[];
  busy?: boolean;
  onUpload: (file: File) => void;
  onAddLink: (url: string, name: string) => void;
  onDelete: (id: string) => void;
}

export function formatSize(bytes?: number | null): string {
  if (bytes == null) {
    return '';
  }
  if (bytes < 1024) {
    return `${bytes} Б`;
  }
  return bytes < 1024 * 1024 ? `${(bytes / 1024).toFixed(1)} КБ` : `${(bytes / 1024 / 1024).toFixed(1)} МБ`;
}

const IMAGE_EXTENSIONS = ['jpg', 'jpeg', 'png', 'gif', 'webp'];

function isImage(name: string): boolean {
  return IMAGE_EXTENSIONS.includes(name.split('.').pop()?.toLowerCase() ?? '');
}

function isHttpUrl(value: string): boolean {
  try {
    const url = new URL(value.trim());
    return url.protocol === 'http:' || url.protocol === 'https:';
  } catch {
    return false;
  }
}

/** Вложения задачи: файлы скачиваются или открываются в новой вкладке без скачивания (если тип позволяет), ссылки открываются в новой вкладке. */
export function ArtifactList({ artifacts, busy = false, onUpload, onAddLink, onDelete }: Props) {
  const fileInput = useRef<HTMLInputElement>(null);
  const [linkOpen, setLinkOpen] = useState(false);
  const [url, setUrl] = useState('');
  const [name, setName] = useState('');
  const [error, setError] = useState('');
  const [pendingDelete, setPendingDelete] = useState<string | null>(null);

  const chooseFile = (file: File | undefined) => {
    setError('');
    if (!file) {
      return;
    }
    const extension = file.name.split('.').pop()?.toLowerCase() ?? '';
    if (!ARTIFACT_EXTENSIONS.includes(extension)) {
      setError('Неподдерживаемый тип файла');
    } else if (file.size > MAX_ARTIFACT_BYTES) {
      setError('Размер файла превышает 10 МБ');
    } else if (file.size === 0) {
      setError('Файл пуст');
    } else {
      onUpload(file);
    }
    if (fileInput.current) {
      fileInput.current.value = '';
    }
  };

  const submitLink = (event: FormEvent) => {
    event.preventDefault();
    if (!isHttpUrl(url)) {
      setError('Допустимы только ссылки http и https');
      return;
    }
    setError('');
    onAddLink(url.trim(), name.trim());
    setUrl('');
    setName('');
    setLinkOpen(false);
  };

  return (
    <section className="artifacts" aria-label="Вложения">
      <h3 className="log__title">Вложения</h3>
      {artifacts.length === 0 && <p className="log__empty">Вложений пока нет</p>}
      <ul className="artifacts__list">
        {artifacts.map((artifact) => (
          <li key={artifact.id} className="artifacts__item">
            <span className="artifacts__kind" aria-hidden="true">
              {artifact.type === 'LINK' ? '🔗' : '📄'}
            </span>
            {artifact.type === 'LINK' ? (
              <a href={artifact.url} target="_blank" rel="noopener noreferrer" className="artifacts__name">
                {artifact.name}
              </a>
            ) : (
              <a href={artifact.url} download={artifact.name} className="artifacts__name">
                {artifact.name}
              </a>
            )}
            {artifact.type === 'FILE' && <span className="artifacts__size">{formatSize(artifact.size)}</span>}
            {artifact.type === 'FILE' && artifact.viewUrl && (
              <a href={artifact.viewUrl} target="_blank" rel="noopener noreferrer" className="btn btn--ghost artifacts__open">
                Открыть
              </a>
            )}
            <button
              type="button"
              className="icon-btn"
              aria-label={`Удалить вложение ${artifact.name}`}
              disabled={busy}
              onClick={() => setPendingDelete(artifact.id)}
            >
              ✕
            </button>
            {artifact.type === 'FILE' && artifact.viewUrl && isImage(artifact.name) && (
              <a href={artifact.viewUrl} target="_blank" rel="noopener noreferrer" className="artifacts__preview-link">
                <img className="artifacts__preview" src={artifact.viewUrl} alt={`Превью: ${artifact.name}`} loading="lazy" />
              </a>
            )}
          </li>
        ))}
      </ul>
      <div className="artifacts__actions">
        <input
          ref={fileInput}
          type="file"
          hidden
          aria-label="Файл вложения"
          onChange={(event) => chooseFile(event.target.files?.[0])}
        />
        <button type="button" className="btn btn--ghost" disabled={busy} onClick={() => fileInput.current?.click()}>
          Добавить файл
        </button>
        <button type="button" className="btn btn--ghost" disabled={busy} onClick={() => setLinkOpen((v) => !v)}>
          Добавить ссылку
        </button>
      </div>
      {linkOpen && (
        <form className="artifacts__link-form" onSubmit={submitLink} noValidate>
          <input className="input" aria-label="Адрес ссылки" placeholder="https://" value={url}
                 onChange={(event) => setUrl(event.target.value)} />
          <input className="input" aria-label="Название ссылки" placeholder="Название (необязательно)" value={name}
                 onChange={(event) => setName(event.target.value)} />
          <button type="submit" className="btn btn--primary" disabled={busy}>
            Сохранить
          </button>
        </form>
      )}
      {error && (
        <span className="field__error" role="alert">
          {error}
        </span>
      )}
      {pendingDelete && (
        <ConfirmDialog
          title="Удалить вложение?"
          onConfirm={() => {
            onDelete(pendingDelete);
            setPendingDelete(null);
          }}
          onCancel={() => setPendingDelete(null)}
        />
      )}
    </section>
  );
}
