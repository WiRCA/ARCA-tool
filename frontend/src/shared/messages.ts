/** The texts of the page. They come from messages.properties through the template, which has to list the same keys. */
export const MESSAGE_KEYS = [
    'dialog.cancel', 'dialog.close',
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
    'dimensions.one', 'dimensions.two', 'dimensionDiagram.link', 'classificationTable.link',
    'tags.tags', 'tags.add', 'tags.edit', 'tags.remove',
] as const;

export type MessageKey = typeof MESSAGE_KEYS[number];

export function message(key: MessageKey): string {
    return window.arca.messages[key];
}
