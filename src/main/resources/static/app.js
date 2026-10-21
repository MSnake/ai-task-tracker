(function () {
    'use strict';

    const API_CALC = '/api/v1/calculation';
    const API_HISTORY = '/api/v1/history';

    const input = document.getElementById('expression');
    const resultEl = document.getElementById('result');
    const errorEl = document.getElementById('error');
    const listEl = document.getElementById('history-list');
    const emptyEl = document.getElementById('history-empty');
    let angleUnit = 'DEG';

    function showError(message) {
        errorEl.textContent = message || '';
    }

    function insert(text) {
        const start = input.selectionStart ?? input.value.length;
        const end = input.selectionEnd ?? input.value.length;
        input.value = input.value.slice(0, start) + text + input.value.slice(end);
        const pos = start + text.length;
        input.setSelectionRange(pos, pos);
        input.focus();
        showError('');
    }

    function clearAll() {
        input.value = '';
        resultEl.textContent = '0';
        showError('');
        input.focus();
    }

    function backspace() {
        const start = input.selectionStart ?? input.value.length;
        const end = input.selectionEnd ?? input.value.length;
        if (start !== end) {
            insert('');
            return;
        }
        if (start > 0) {
            input.value = input.value.slice(0, start - 1) + input.value.slice(end);
            input.setSelectionRange(start - 1, start - 1);
        }
        input.focus();
        showError('');
    }

    async function calculate() {
        showError('');
        try {
            const response = await fetch(API_CALC, {
                method: 'POST',
                headers: {'Content-Type': 'application/json'},
                credentials: 'same-origin',
                body: JSON.stringify({expression: input.value, angleUnit: angleUnit})
            });
            const data = await response.json();
            if (!response.ok) {
                showError(data.message || 'Ошибка вычисления');
                return;
            }
            resultEl.textContent = data.result;
            setTimeout(loadHistory, 150);
        } catch (e) {
            showError('Не удалось связаться с сервером');
        }
    }

    function renderHistory(items) {
        listEl.textContent = '';
        emptyEl.hidden = items.length > 0;
        items.forEach(function (item) {
            const li = document.createElement('li');
            li.title = item.angleUnit;
            const expr = document.createElement('span');
            expr.textContent = item.expression + ' = ';
            const res = document.createElement('span');
            res.className = 'res';
            res.textContent = item.result;
            li.append(expr, res);
            li.addEventListener('click', function () {
                input.value = item.expression;
                setAngleUnit(item.angleUnit);
                showError('');
                input.focus();
            });
            listEl.appendChild(li);
        });
    }

    async function loadHistory() {
        try {
            const response = await fetch(API_HISTORY + '?limit=50', {credentials: 'same-origin'});
            if (response.ok) {
                renderHistory(await response.json());
            }
        } catch (e) {
            showError('Не удалось загрузить историю');
        }
    }

    async function clearHistory() {
        try {
            await fetch(API_HISTORY, {method: 'DELETE', credentials: 'same-origin'});
            renderHistory([]);
        } catch (e) {
            showError('Не удалось очистить историю');
        }
    }

    function setAngleUnit(unit) {
        angleUnit = unit === 'RAD' ? 'RAD' : 'DEG';
        document.querySelectorAll('.mode-btn').forEach(function (b) {
            b.classList.toggle('active', b.dataset.unit === angleUnit);
        });
    }

    document.getElementById('keys').addEventListener('click', function (event) {
        const button = event.target.closest('button');
        if (!button) {
            return;
        }
        if (button.dataset.insert !== undefined) {
            insert(button.dataset.insert);
        } else if (button.dataset.action === 'clear') {
            clearAll();
        } else if (button.dataset.action === 'back') {
            backspace();
        } else if (button.dataset.action === 'equals') {
            calculate();
        }
    });

    document.querySelectorAll('.mode-btn').forEach(function (b) {
        b.addEventListener('click', function () {
            setAngleUnit(b.dataset.unit);
            input.focus();
        });
    });

    input.addEventListener('keydown', function (event) {
        if (event.key === 'Enter') {
            event.preventDefault();
            calculate();
        } else if (event.key === 'Escape') {
            event.preventDefault();
            clearAll();
        }
    });

    document.getElementById('clear-history').addEventListener('click', clearHistory);

    loadHistory();
})();
