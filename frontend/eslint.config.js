// @ts-check
const eslint = require('@eslint/js');
const tseslint = require('typescript-eslint');
const angular = require('angular-eslint');
const unusedImports = require('eslint-plugin-unused-imports');

/** @type {import('eslint').ESLint.Plugin} */
const designPlugin = {
  rules: {
    'no-sub-xs-text': {
      meta: {
        type: 'problem',
        docs: { description: 'Disallow font sizes smaller than 12px (text-[0..11px]) in feature templates.' },
        messages: {
          subXs: 'Avoid "{{match}}" (< 12px). Use text-xs (12px) minimum (see DESIGN.md).',
        },
      },
      create(context) {
        const re = /\btext-\[(?:[0-9]|1[01])px\]/g;
        return {
          TextAttribute(node) {
            if (node.name !== 'class') return;
            for (const m of node.value.matchAll(re)) {
              context.report({ node, messageId: 'subXs', data: { match: m[0] } });
            }
          },
        };
      },
    },
    'no-raw-form-elements': {
      meta: {
        type: 'problem',
        docs: { description: 'Disallow raw <select> and bare <textarea> (without nz-input) in feature templates.' },
        messages: {
          rawEl: 'Use ng-zorro/shared UI wrapper instead of raw <{{tag}}> (see DESIGN.md).',
        },
      },
      create(context) {
        return {
          Element(node) {
            if (node.name === 'select') {
              context.report({ node, messageId: 'rawEl', data: { tag: 'select' } });
            } else if (node.name === 'textarea') {
              const hasNzInput = (node.attributes || []).some((a) => a.name === 'nz-input');
              if (!hasNzInput) {
                context.report({ node, messageId: 'rawEl', data: { tag: 'textarea' } });
              }
            }
          },
        };
      },
    },
    'no-admin-min-h-dvh': {
      meta: {
        type: 'problem',
        docs: { description: 'Disallow min-h-dvh/min-h-screen inside admin feature templates (causes double scrollbars).' },
        messages: {
          noMinH: 'Avoid "{{match}}" inside admin feature templates. Use .admin-page instead (see design-system.md).',
        },
      },
      create(context) {
        const re = /\bmin-h-(?:dvh|screen)\b/g;
        return {
          TextAttribute(node) {
            if (node.name !== 'class') return;
            for (const m of node.value.matchAll(re)) {
              context.report({ node, messageId: 'noMinH', data: { match: m[0] } });
            }
          },
        };
      },
    },
    'no-admin-slop': {
      meta: {
        type: 'problem',
        docs: { description: 'Disallow pill/gradient/heavy-shadow/bento-card AI slop utilities inside admin templates.' },
        messages: {
          slop: 'Avoid "{{match}}" inside admin templates. Use Stripe/Linear 6px/8px tokens (.admin-surface, .admin-dense-table) instead.',
        },
      },
      create(context) {
        const re = /\b(?:rounded-2xl|rounded-full|shadow-(?:lg|xl|2xl)|bg-gradient-\S+|animate-ping|bento-card)\b/g;
        return {
          TextAttribute(node) {
            if (node.name !== 'class') return;
            for (const m of node.value.matchAll(re)) {
              context.report({ node, messageId: 'slop', data: { match: m[0] } });
            }
          },
        };
      },
    },
  },
};

module.exports = tseslint.config(
  {
    ignores: ['dist/**', 'projects/**'],
  },
  {
    files: ['**/*.ts'],
    extends: [
      eslint.configs.recommended,
      ...tseslint.configs.recommended,
      ...angular.configs.tsRecommended,
    ],
    processor: angular.processInlineTemplates,
    plugins: { 'unused-imports': unusedImports },
    rules: {
      'no-unused-vars': 'off',
      '@typescript-eslint/no-unused-vars': 'off',
      'unused-imports/no-unused-imports': 'error',
      'unused-imports/no-unused-vars': [
        'warn',
        {
          vars: 'all',
          varsIgnorePattern: '^_',
          args: 'after-used',
          argsIgnorePattern: '^_',
        },
      ],
      '@typescript-eslint/no-explicit-any': 'warn',
      '@angular-eslint/directive-selector': [
        'error',
        { type: 'attribute', prefix: 'dawn', style: 'camelCase' },
      ],
      '@angular-eslint/component-selector': [
        'error',
        { type: 'element', prefix: 'app', style: 'kebab-case' },
      ],
    },
  },
  {
    files: ['**/*.html'],
    extends: [
      ...angular.configs.templateRecommended,
      ...angular.configs.templateAccessibility,
    ],
  },
  {
    files: ['src/app/**/*.ts'],
    ignores: ['src/app/**/*.spec.ts'],
    rules: {
      // Soft SOLID guardrail: keep components/services focused (<= 400 logical lines).
      'max-lines': ['warn', { max: 400, skipBlankLines: true, skipComments: true }],
    },
  },
  {
    files: ['src/app/features/**/*.ts'],
    ignores: ['src/app/features/**/*.spec.ts'],
    rules: {
      // Soft DIP guardrail: move HTTP calls into domain/*/data-access/*.service.ts.
      'no-restricted-imports': [
        'warn',
        {
          paths: [
            {
              name: '@angular/common/http',
              importNames: ['HttpClient'],
              message: 'Inject HttpClient inside domain/*/data-access/*.service.ts instead of features/.',
            },
          ],
        },
      ],
    },
  },
  {
    files: ['src/app/features/**/*.html'],
    plugins: { design: designPlugin },
    rules: {
      // Promote to 'error' in Wave 4 once legacy templates are migrated.
      'design/no-sub-xs-text': 'warn',
      'design/no-raw-form-elements': 'warn',
    },
  },
  {
    files: ['src/app/features/admin/**/*.html'],
    plugins: { design: designPlugin },
    rules: {
      'design/no-admin-min-h-dvh': 'error',
      'design/no-admin-slop': 'error',
    },
  },
);
