/**
 * The texts that the pages use. They come from messages.properties. The template of a page tells which groups of them
 * the page gets, and messages.test.ts checks that nothing is missing.
 */
export const MESSAGE_KEYS = [
    'dialog.ok', 'dialog.cancel', 'dialog.close',
    'editor.help1', 'editor.help2', 'editor.keyboardHelp', 'editor.addRelationInfo1', 'editor.addRelationInfo2',
    'editor.loginHelp1', 'editor.loginHelp2', 'editor.changeFailed1', 'editor.changeFailed2', 'editor.changeFailedReload',
    'editor.addCause', 'editor.addRelation', 'editor.addCorrection', 'editor.delete', 'editor.renameCause',
    'editor.likeCause', 'editor.dislikeCause', 'editor.singlePoint', 'editor.multiplePoints', 'editor.deleteRelation',
    'editor.zoom', 'editor.zoomIn', 'editor.zoomOut',
    'addCause.title', 'addCause.name', 'addNewCauseAndClassify.title', 'renameCause.title', 'renameCause.newName',
    'addCorrectiveAction.title', 'addCorrectiveAction.name', 'addCorrectiveAction.description', 'addCorrectiveAction.submit',
    'addCorrectiveAction.success', 'addCorrectiveAction.ideaHeader',
    'tagCause.title', 'tagCause.processArea', 'tagCause.causeClass', 'tagCause.remove',
    'addClassification.title', 'addClassification.classificationName', 'addClassification.classificationType',
    'addClassification.classificationAbbreviation', 'addClassification.classificationExplanation',
    'editClassification.title', 'editClassification.classification', 'removeClassification.title',
    'dimensions.one', 'dimensions.two',
    'causeGraph.link', 'dimensionDiagram.link', 'classificationTable.link',
    'editor.openEdge', 'editor.closeEdge', 'editor.showRelatedCauseNames', 'relatedCauses',
    'dimensionDiagramConfiguration.link',
    'dimensionDiagramConfiguration.weight', 'dimensionDiagramConfiguration.weightOn', 'dimensionDiagramConfiguration.weightOff',
    'dimensionDiagramConfiguration.weightOnLegend', 'dimensionDiagramConfiguration.weightOffLegend',
    'dimensionDiagramConfiguration.color', 'dimensionDiagramConfiguration.colorOn', 'dimensionDiagramConfiguration.colorOff',
    'dimensionDiagramConfiguration.colorOnLegend', 'dimensionDiagramConfiguration.colorOffLegend',
    'dimensionDiagramConfiguration.glow', 'dimensionDiagramConfiguration.glowOn', 'dimensionDiagramConfiguration.glowOff',
    'dimensionDiagramConfiguration.glowOnLegend', 'dimensionDiagramConfiguration.glowOffLegend',
    'dimensionDiagramConfiguration.simplicity', 'dimensionDiagramConfiguration.weighting',
    'tags.tags', 'tags.add', 'tags.edit', 'tags.remove',
] as const;

export type MessageKey = typeof MESSAGE_KEYS[number];

export function message(key: MessageKey): string {
    return window.arca.messages[key]!;
}
