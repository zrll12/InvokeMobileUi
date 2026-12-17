// Adapter for InvokeAI's v7.0.0 compiler. Upstream sources are bundled without modification.
import type { GenerationModelCatalogItem as Model } from './src/features/generation/core/contracts';
import type { GenerateModelConfig, GenerateSettings } from './src/features/generation/core/types';
import type { GenerateComponentValueKey } from './src/features/generation/core/componentSlots';
import type { ArchitectureCapabilitiesRow } from './src/features/models/core/architectureCapabilities';

import {
  getComponentPolicyContext,
  getComponentSectionPolicy,
  getDefaultGenerateSettings,
  getGenerationDimensions,
  getGenerationModelAvailabilityReasons,
  getGenerationValidationIssues,
  getModelDefaultComponents,
  getRecallDefaultVae,
  isArchitectureDescribed,
  isComponentCompatibleWithModel,
  isGenerateModelSelectable,
  resolveModelDefaultVae,
} from './src/features/generation/core/baseGenerationPolicies';
import { servesAsType } from './src/features/generation/core/componentCompatibility';
import { GENERATE_COMPONENT_VALUE_KEYS } from './src/features/generation/core/componentSlots';
import { planGenerateSubmission } from './src/features/generation/core/dynamicPrompts';
import { compileGenerateGraph } from './src/features/generation/core/graph';
import { isVaeModelConfig } from './src/features/generation/core/settings';
import { withArchitectureCapabilities } from './src/features/models/core/architectureCapabilities';
import { planGenerateSubmissionBatch } from './src/features/queue/core/promptBatch';

type Selections = Record<string, string>;

interface Catalog {
  capabilities: ArchitectureCapabilitiesRow[];
  models: Model[];
}

interface Selection extends Catalog {
  modelKey: string;
  selections: Selections;
  useDefaults: boolean;
}

interface CompileInput extends Selection {
  prompt: string;
  width: number;
  height: number;
  steps: number;
  seed: number;
  boardId: string;
  projectSettings: { useCpuNoise: boolean; useNsfwChecker: boolean; useWatermark: boolean };
}

const supported = (model: Model): model is GenerateModelConfig => {
  if (!isGenerateModelSelectable(model) || !isArchitectureDescribed(model) || model.is_missing) return false;
  const defaults = getDefaultGenerateSettings(model);
  return !getGenerationValidationIssues(model, defaults).some(({ target }) => target.section === 'model');
};

const modelFor = (input: Selection) => {
  const model = input.models.find(({ key }) => key === input.modelKey);
  if (!model || !supported(model)) throw new Error('This model does not support text-to-image generation.');
  return model;
};

const settingsFor = ({ models, selections, useDefaults }: Selection, model: GenerateModelConfig) => {
  let settings = getDefaultGenerateSettings(model);
  for (const key of GENERATE_COMPONENT_VALUE_KEYS) {
    const selected = selections[key];
    if (!selected) continue;
    const record = models.find((entry) => entry.key === selected && !entry.is_missing);
    if (record) settings = { ...settings, [key]: record };
    else throw new Error('A selected component is no longer installed.');
  }
  if (useDefaults) settings = { ...settings, ...getModelDefaultComponents(model, settings, models) };
  settings = chooseComponentSource(models, model, settings);
  if (!useDefaults) return settings;

  if (!selections.vae && !settings.vae) {
    const defaultVae = getRecallDefaultVae(resolveModelDefaultVae(model, settings, models.filter(isVaeModelConfig)));
    if (defaultVae) settings = { ...settings, vae: defaultVae };
  }
  // On first use, fill an unambiguous required slot when the model has no configured default for it.
  for (const slot of getComponentSectionPolicy(model, settings).slots) {
    if (settings[slot.key] || !slot.required?.(getComponentPolicyContext(model, settings))) continue;
    const candidates = candidatesFor(models, model, settings, slot.key);
    if (candidates.length === 1) settings = { ...settings, [slot.key]: candidates[0] };
  }
  return settings;
};

const candidatesFor = (
  models: Model[], model: GenerateModelConfig, settings: GenerateSettings, key: GenerateComponentValueKey
) => {
  const slot = getComponentSectionPolicy(model, settings).slots.find((entry) => entry.key === key);
  return models.filter((candidate) =>
    !candidate.is_missing && slot?.modelTypes.some((type) => servesAsType(candidate, type)) &&
    isComponentCompatibleWithModel(model, settings, key, candidate)
  );
};

// The mobile form exposes individual components. Find a bundle internally if installed components cannot fill the slots.
const chooseComponentSource = (models: Model[], model: GenerateModelConfig, settings: GenerateSettings) => {
  if (settings.componentSourceModel) return settings;

  const lacksRequiredComponent = (values: GenerateSettings) => {
    const ctx = getComponentPolicyContext(model, values);
    return getComponentSectionPolicy(model, values).slots.some((slot) =>
      slot.required?.(ctx) && !values[slot.key] && (
        slot.key === 'componentSourceModel' || candidatesFor(models, model, values, slot.key).length === 0
      )
    );
  };
  if (!lacksRequiredComponent(settings)) return settings;

  const source = candidatesFor(models, model, settings, 'componentSourceModel').find((candidate) =>
    !lacksRequiredComponent({ ...settings, componentSourceModel: candidate } as GenerateSettings)
  );
  return source ? { ...settings, componentSourceModel: source } as GenerateSettings : settings;
};

const describe = (input: Catalog) => withArchitectureCapabilities(input.capabilities, () =>
  input.models.filter((model) => model.type === 'main' || model.type === 'external_image_generator')
    .map((model) => ({
      key: model.key,
      supported: supported(model),
      dimensions: getGenerationDimensions(model),
      defaultSteps: isGenerateModelSelectable(model) && isArchitectureDescribed(model)
        ? getDefaultGenerateSettings(model).steps : 8,
    }))
);

const components = (input: Selection) => withArchitectureCapabilities(input.capabilities, () => {
  const model = modelFor(input);
  const settings = settingsFor(input, model);
  const ctx = getComponentPolicyContext(model, settings);
  return getComponentSectionPolicy(model, settings).slots
    .filter((slot) => !slot.neverLoaded?.(ctx) && slot.inUse?.(ctx) !== false)
    .map((slot) => ({
      key: slot.key,
      label: slot.label,
      required: slot.required?.(ctx) ?? false,
      selectedKey: settings[slot.key]?.key ?? null,
      candidateKeys: candidatesFor(input.models, model, settings, slot.key).map(({ key }) => key),
    }));
});

const compile = (input: CompileInput) => withArchitectureCapabilities(input.capabilities, () => {
  const model = modelFor(input);
  const settings: GenerateSettings = {
    ...settingsFor(input, model),
    positivePrompt: input.prompt,
    width: input.width,
    height: input.height,
    aspectRatioValue: input.width / input.height,
    steps: input.steps,
    seed: input.seed,
    seedMode: 'fixed',
    dynamicPromptsEnabled: false,
  };
  const missing = getGenerationModelAvailabilityReasons(model, settings, input.models);
  if (missing.length > 0) throw new Error(missing[0]);
  const compiled = compileGenerateGraph(settings, model, 'gallery', input.projectSettings);
  const output = compiled.backendGraph.nodes.canvas_output;
  if (!output || output.is_intermediate !== false) throw new Error('The model did not produce a gallery output.');
  output.board = { board_id: input.boardId };

  const plan = planGenerateSubmissionBatch({
    ...planGenerateSubmission(settings).submission,
    negativePromptNodeId: compiled.negativePromptNodeId,
    positivePromptNodeId: compiled.positivePromptNodeId,
    seedNodeId: compiled.seedNodeId,
  });
  return { graph: compiled.backendGraph, ...plan };
});

Object.assign(globalThis, { invokeMobileCompiler: { describe, components, compile } });
