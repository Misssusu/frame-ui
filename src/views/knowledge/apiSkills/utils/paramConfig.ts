import type { FlatParameter } from './openApiParser';
import { isPlainObject } from 'lodash';

export interface EditableFlatParameter extends FlatParameter {
	originalDescription?: string;
}

interface SavedParamConfigPayload {
  version: 2;
  fields: FlatParameter[];
}

export interface ParsedParamConfig {
  fields?: FlatParameter[];
  descriptionMap: Record<string, string>;
}

function parseRawConfig(raw: unknown): unknown {
  if (typeof raw !== 'string') {
    return raw;
  }

  try {
    return JSON.parse(raw);
  } catch (error) {
    return null;
  }
}

function normalizeFlatParameter(raw: unknown): FlatParameter | null {
  if (!isPlainObject(raw)) {
    return null;
  }

  const key = typeof raw.key === 'string' ? raw.key : '';
  const name = typeof raw.name === 'string' ? raw.name : key;

  if (!key) {
    return null;
  }

  return {
    key,
    name,
    type: typeof raw.type === 'string' ? raw.type : 'string',
    required: Boolean(raw.required),
    description: typeof raw.description === 'string' ? raw.description : '',
  };
}

export function cloneEditableField(field: FlatParameter): EditableFlatParameter {
  return {
    ...field,
    originalDescription: field.description || '',
  };
}

export function toStoredField(field: EditableFlatParameter): FlatParameter {
  return {
    key: field.key,
    name: field.name,
    type: field.type,
    required: field.required,
    description: field.description || '',
  };
}

export function buildDescriptionMap(fields: Array<Pick<FlatParameter, 'key' | 'description'>>): Record<string, string> {
  return fields.reduce<Record<string, string>>((result, field) => {
    if (field.description) {
      result[field.key] = field.description;
    }
    return result;
  }, {});
}

export function parseSavedParamConfig(raw: unknown): ParsedParamConfig {
  const parsed = parseRawConfig(raw);

  if (!isPlainObject(parsed)) {
    return { descriptionMap: {} };
  }

  const fieldList = Array.isArray(parsed.fields) ? parsed.fields : null;
  if (fieldList) {
    const fields = fieldList
      .map((field) => normalizeFlatParameter(field))
      .filter((field): field is FlatParameter => field !== null);

    return {
      fields,
      descriptionMap: buildDescriptionMap(fields),
    };
  }

  const descriptionMap = Object.entries(parsed).reduce<Record<string, string>>((result, [key, value]) => {
    if (typeof value === 'string') {
      result[key] = value;
    }
    return result;
  }, {});

  return { descriptionMap };
}

export function mergeSavedFields(
  swaggerFields: EditableFlatParameter[],
  savedConfig?: ParsedParamConfig,
): EditableFlatParameter[] {
  if (!savedConfig) {
    return swaggerFields;
  }

  if (savedConfig.fields) {
    const swaggerFieldMap = new Map(swaggerFields.map((field) => [field.key, field]));

    return savedConfig.fields.map((field) => {
      const swaggerField = swaggerFieldMap.get(field.key);

      return {
        ...field,
        originalDescription: (swaggerField?.originalDescription ?? swaggerField?.description ?? field.description) || '',
      };
    });
  }

  return swaggerFields.map((field) => ({
    ...field,
    description: savedConfig.descriptionMap[field.key] ?? field.description,
    originalDescription: (field.originalDescription ?? field.description) || '',
  }));
}

export function createSavedParamConfig(fields: EditableFlatParameter[]): SavedParamConfigPayload {
  return {
    version: 2,
    fields: fields.map((field) => toStoredField(field)),
  };
}
