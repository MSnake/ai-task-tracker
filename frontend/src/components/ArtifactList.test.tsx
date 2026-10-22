import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { vi } from 'vitest';

import type { Artifact } from '../api/types';
import { ArtifactList, formatSize } from './ArtifactList';

const file: Artifact = {
  id: 'a1', taskId: 't1', type: 'FILE', name: 'report.docx', size: 2048,
  url: '/api/v1/task/t1/artifact/a1/download', createTime: '2026-10-22T10:00:00Z',
};
const link: Artifact = {
  id: 'a2', taskId: 't1', type: 'LINK', name: 'Документация', url: 'https://example.com/doc',
  createTime: '2026-10-22T10:00:00Z',
};

function setup(artifacts: Artifact[] = [file, link]) {
  const handlers = { onUpload: vi.fn(), onAddLink: vi.fn(), onDelete: vi.fn() };
  render(<ArtifactList artifacts={artifacts} {...handlers} />);
  return handlers;
}

describe('ArtifactList', () => {
  it('показывает «Вложений пока нет» для пустого списка', () => {
    setup([]);

    expect(screen.getByText('Вложений пока нет')).toBeInTheDocument();
  });

  it('файл скачивается, ссылка открывается в новой вкладке', () => {
    setup();

    const download = screen.getByRole('link', { name: 'report.docx' });
    expect(download).toHaveAttribute('href', file.url);
    expect(download).toHaveAttribute('download', 'report.docx');
    expect(screen.getByText('2.0 КБ')).toBeInTheDocument();

    const external = screen.getByRole('link', { name: 'Документация' });
    expect(external).toHaveAttribute('href', 'https://example.com/doc');
    expect(external).toHaveAttribute('target', '_blank');
    expect(external).toHaveAttribute('rel', expect.stringContaining('noopener'));
  });

  it('загружает допустимый файл', async () => {
    const user = userEvent.setup({ applyAccept: false });
    const { onUpload } = setup([]);

    await user.upload(screen.getByLabelText('Файл вложения'), new File(['x'], 'notes.txt', { type: 'text/plain' }));

    expect(onUpload).toHaveBeenCalledTimes(1);
  });

  it('отклоняет недопустимое расширение и большой файл', async () => {
    const user = userEvent.setup({ applyAccept: false });
    const { onUpload } = setup([]);

    await user.upload(screen.getByLabelText('Файл вложения'), new File(['x'], 'run.exe'));
    expect(screen.getByRole('alert')).toHaveTextContent('Неподдерживаемый тип файла');

    const big = new File([new Uint8Array(10 * 1024 * 1024 + 1)], 'big.txt');
    await user.upload(screen.getByLabelText('Файл вложения'), big);
    expect(screen.getByRole('alert')).toHaveTextContent('Размер файла превышает 10 МБ');
    expect(onUpload).not.toHaveBeenCalled();
  });

  it('добавляет http-ссылку и отклоняет опасную', async () => {
    const user = userEvent.setup();
    const { onAddLink } = setup([]);

    await user.click(screen.getByRole('button', { name: 'Добавить ссылку' }));
    await user.type(screen.getByLabelText('Адрес ссылки'), 'javascript:alert(1)');
    await user.click(screen.getByRole('button', { name: 'Сохранить' }));
    expect(screen.getByRole('alert')).toHaveTextContent('Допустимы только ссылки http и https');
    expect(onAddLink).not.toHaveBeenCalled();

    await user.clear(screen.getByLabelText('Адрес ссылки'));
    await user.type(screen.getByLabelText('Адрес ссылки'), 'https://example.com/x');
    await user.type(screen.getByLabelText('Название ссылки'), 'Пример');
    await user.click(screen.getByRole('button', { name: 'Сохранить' }));
    expect(onAddLink).toHaveBeenCalledWith('https://example.com/x', 'Пример');
  });

  it('удаление требует подтверждения', async () => {
    const user = userEvent.setup();
    const { onDelete } = setup();

    await user.click(screen.getByRole('button', { name: 'Удалить вложение report.docx' }));
    expect(screen.getByText('Удалить вложение?')).toBeInTheDocument();
    expect(onDelete).not.toHaveBeenCalled();
    await user.click(screen.getByRole('button', { name: 'Удалить' }));

    expect(onDelete).toHaveBeenCalledWith('a1');
  });

  it('форматирует размер', () => {
    expect(formatSize(512)).toBe('512 Б');
    expect(formatSize(3 * 1024 * 1024)).toBe('3.0 МБ');
  });
});

describe('ArtifactList: просмотр без скачивания', () => {
  it('кнопка «Открыть» открывает файл в новой вкладке, если тип позволяет', () => {
    const image: Artifact = {
      ...file, id: 'a3', name: 'screen.png', viewUrl: '/api/v1/task/t1/artifact/a3/view',
    };
    render(<ArtifactList artifacts={[image, file]} onUpload={vi.fn()} onAddLink={vi.fn()} onDelete={vi.fn()} />);

    const open = screen.getAllByRole('link', { name: 'Открыть' });
    expect(open).toHaveLength(1);
    expect(open[0]).toHaveAttribute('href', image.viewUrl);
    expect(open[0]).toHaveAttribute('target', '_blank');
    expect(open[0]).toHaveAttribute('rel', expect.stringContaining('noopener'));
    expect(screen.getByAltText('Превью: screen.png')).toBeInTheDocument();
  });

  it('для docx кнопки «Открыть» нет, остаётся скачивание', () => {
    setup([file]);

    expect(screen.queryByRole('link', { name: 'Открыть' })).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'report.docx' })).toHaveAttribute('download', 'report.docx');
  });
});
