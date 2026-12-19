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
    'button.prev', 'button.next',
    'user.noRCACases', 'user.table.title.caseName', 'user.table.title.modified', 'user.table.title.created', 'user.table.title.owner',
    'user.table.title.actions', 'editRCA.link', 'rcaCase.csv.exportCSV', 'rcacase.share',
    'rcacase.share.dialog.title', 'rcacase.share.dialog.inviteEmail', 'rcacase.share.dialog.submitForm', 'rcacase.share.dialog.whoHasAccess',
    'rcacase.share.dialog.name', 'rcacase.share.dialog.email', 'rcacase.share.dialog.actions', 'rcacase.share.dialog.remove', 'rcacase.share.dialog.close',
    'rcacase.share.dialog.success', 'rcacase.share.dialog.invalidEmail', 'rcacase.share.dialog.mailFailed', 'rcacase.share.dialog.alreadyInvited',
    'classificationTablePage.title', 'classificationTablePage.causes', 'classificationTablePage.liked', 'classificationTablePage.corrections',
    'classificationTablePage.piechartforprocessareacauses', 'classificationTablePage.piechartforcauseclasscauses',
    'classificationTablePage.piechartforprocessarealiked', 'classificationTablePage.piechartforcauseclassliked',
    'classificationTablePage.piechartforprocessareacorrections', 'classificationTablePage.piechartforcauseclasscorrections',
    'monitoring.help1', 'monitoring.help2', 'monitoring.selectFilterTitle', 'monitoring.causesCheckbox', 'monitoring.correctionsCheckbox',
    'monitoring.myCasesRadio', 'monitoring.casesSharedWithMeRadio', 'monitoring.showDimensionDiagram', 'monitoring.showClassificationTable',
    'monitoring.selectCaseTitle', 'monitoring.selectAllCasesButton', 'monitoring.noCasesFound', 'monitoring.noMatchingItemsFound', 'monitoring.loadFailed',
    'monitoring.causesAndCorrections', 'monitoring.classificationTable', 'monitoring.dimensionDiagram', 'monitoring.rootNode', 'monitoring.csv.exportCSV',
    'monitoring.numberOfCorrections', 'monitoring.causeName', 'monitoring.correctionNameAndDescription', 'monitoring.relatedCase',
    'monitoring.status', 'monitoring.score', 'monitoring.commands',
    'monitoring.statusCause.DETECTED', 'monitoring.statusCause.ELIMINATION', 'monitoring.statusCause.WILL_NOT_FIX', 'monitoring.statusCause.FIXED',
    'monitoring.statusCorrection.IDEA', 'monitoring.statusCorrection.WILL_BE_IMPLEMENTED', 'monitoring.statusCorrection.IMPLEMENTED',
    'monitoring.statusCorrection.REJECTED',
] as const;

export type MessageKey = typeof MESSAGE_KEYS[number];

export function message(key: MessageKey): string {
    return window.arca.messages[key]!;
}
