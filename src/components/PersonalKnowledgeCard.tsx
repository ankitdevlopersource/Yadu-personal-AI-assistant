import React, { useMemo, useRef, useState } from 'react';
import {
  AlertTriangle,
  Check,
  Database,
  Download,
  Eye,
  FileSpreadsheet,
  FileText,
  RefreshCw,
  Search,
  ShieldCheck,
  Trash2,
  Upload,
  X,
} from 'lucide-react';
import { CHATGPT_FILL_PROMPT, generatePdfInstructionsBytes, generateSampleExcelBytes } from '../engine/knowledgeTemplates';
import { parseUploadedKnowledgeFile } from '../engine/documentParser';
import { queryPersonalKnowledgeBase } from '../engine/personalRagEngine';
import type {
  KnowledgeDocument,
  KnowledgeRagResult,
  KnowledgeRecord,
  MemoryItem,
  ParsedDocumentPreview,
  ThemePalette,
  UserProfile,
} from '../engine/types';

interface PersonalKnowledgeCardProps {
  palette: ThemePalette;
  personalKnowledgeEnabled: boolean;
  activeProfileScopeId: string;
  documents: KnowledgeDocument[];
  records: KnowledgeRecord[];
  memories: MemoryItem[];
  userProfile: UserProfile;
  memoryEnabled: boolean;
  onToggleEnabled: (enabled: boolean) => void;
  onChangeProfileScope: (scopeId: string) => void;
  onApproveDocumentBatch: (
    doc: KnowledgeDocument,
    records: KnowledgeRecord[],
    replacingDocId?: string,
  ) => void;
  onToggleDocumentEnabled: (docId: string, enabled: boolean) => void;
  onReprocessDocument: (docId: string) => void;
  onDeleteDocument: (docId: string, deleteRecords: boolean) => void;
  onDeleteRecord: (recordId: string) => void;
  onRebuildIndex: () => void;
  onClearKnowledgeBase: () => void;
}

function formatBytes(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
}

function triggerDownload(bytes: Uint8Array, fileName: string, mimeType: string) {
  const copy = new Uint8Array(bytes.length);
  copy.set(bytes);
  const blob = new Blob([copy.buffer], { type: mimeType });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = fileName;
  a.click();
  window.setTimeout(() => URL.revokeObjectURL(url), 1000);
}

export const PersonalKnowledgeCard: React.FC<PersonalKnowledgeCardProps> = ({
  palette,
  personalKnowledgeEnabled,
  activeProfileScopeId,
  documents,
  records,
  memories,
  userProfile,
  memoryEnabled,
  onToggleEnabled,
  onChangeProfileScope,
  onApproveDocumentBatch,
  onToggleDocumentEnabled,
  onReprocessDocument,
  onDeleteDocument,
  onDeleteRecord,
  onRebuildIndex,
  onClearKnowledgeBase,
}) => {
  const excelInputRef = useRef<HTMLInputElement | null>(null);
  const docInputRef = useRef<HTMLInputElement | null>(null);
  const replaceInputRef = useRef<HTMLInputElement | null>(null);

  const [replacingDocId, setReplacingDocId] = useState<string | null>(null);
  const [stagedPreview, setStagedPreview] = useState<ParsedDocumentPreview | null>(null);
  const [selectedRecordIds, setSelectedRecordIds] = useState<Set<string>>(new Set());
  const [inspectDocId, setInspectDocId] = useState<string | null>(null);
  const [uploadError, setUploadError] = useState('');
  const [statusNotice, setStatusNotice] = useState('');
  const [showPromptBox, setShowPromptBox] = useState(false);
  const [copiedPrompt, setCopiedPrompt] = useState(false);
  const [kbSearch, setKbSearch] = useState('');
  const [newScopeInput, setNewScopeInput] = useState('');
  const [testQuestion, setTestQuestion] = useState('');
  const [testAnswer, setTestAnswer] = useState<KnowledgeRagResult | null>(null);

  const scopedDocs = useMemo(
    () => documents.filter((d) => d.profileScopeId === activeProfileScopeId),
    [documents, activeProfileScopeId],
  );

  const scopedRecords = useMemo(
    () => records.filter((r) => r.profileScopeId === activeProfileScopeId),
    [records, activeProfileScopeId],
  );

  const filteredRecords = useMemo(() => {
    const q = kbSearch.trim().toLowerCase();
    return scopedRecords.filter((r) => {
      if (inspectDocId && r.documentId !== inspectDocId) return false;
      if (!q) return true;
      return (
        r.content.toLowerCase().includes(q) ||
        r.worksheetOrSection.toLowerCase().includes(q) ||
        r.documentName.toLowerCase().includes(q) ||
        r.normalizedCategory.toLowerCase().includes(q)
      );
    });
  }, [scopedRecords, kbSearch, inspectDocId]);

  const availableScopes = useMemo(() => {
    const set = new Set<string>(['default']);
    if (userProfile.isOwnerPreset) set.add('ankit-owner');
    documents.forEach((d) => set.add(d.profileScopeId));
    set.add(activeProfileScopeId);
    return Array.from(set);
  }, [documents, userProfile.isOwnerPreset, activeProfileScopeId]);

  const handleFileChosen = async (file: File | undefined, replaceTargetId?: string) => {
    if (!file) return;
    setUploadError('');
    setStatusNotice('');
    try {
      const buf = await file.arrayBuffer();
      const preview = parseUploadedKnowledgeFile({
        fileName: file.name,
        bytes: new Uint8Array(buf),
        profileScopeId: activeProfileScopeId,
        existingRecords: scopedRecords,
        replacingDocumentId: replaceTargetId,
      });
      setStagedPreview(preview);
      setSelectedRecordIds(new Set(preview.records.map((r) => r.id)));
      setStatusNotice(
        `Parsed ${preview.records.length} records from ${file.name}. Review below and tap Approve & Save.`,
      );
    } catch (err) {
      setUploadError(err instanceof Error ? err.message : 'Unable to process uploaded file.');
    } finally {
      setReplacingDocId(null);
    }
  };

  const handleApprovePreview = () => {
    if (!stagedPreview) return;
    const chosen = stagedPreview.records.filter((r) => selectedRecordIds.has(r.id));
    const finalDoc: KnowledgeDocument = {
      ...stagedPreview.document,
      recordCount: chosen.length,
    };
    const matchedExistingId = documents.some((d) => d.id === finalDoc.id) ? finalDoc.id : undefined;
    onApproveDocumentBatch(finalDoc, chosen, matchedExistingId);
    setStatusNotice(
      `Saved ${chosen.length} approved facts from "${finalDoc.fileName}" into local profile "${activeProfileScopeId}".`,
    );
    setStagedPreview(null);
    setSelectedRecordIds(new Set());
  };

  const handleRunTestRag = (e: React.FormEvent) => {
    e.preventDefault();
    const q = testQuestion.trim();
    if (!q) return;
    const res = queryPersonalKnowledgeBase({
      query: q,
      profileScopeId: activeProfileScopeId,
      personalKnowledgeEnabled,
      documents,
      records,
      memories,
      userProfile,
      memoryEnabled,
    });
    setTestAnswer(res);
  };

  const switchProfileScope = (nextScope: string) => {
    setStagedPreview(null);
    setSelectedRecordIds(new Set());
    setInspectDocId(null);
    setTestAnswer(null);
    setUploadError('');
    setStatusNotice(`Switched active profile scope to "${nextScope}".`);
    onChangeProfileScope(nextScope);
  };

  return (
    <div
      data-testid="personal-yadu-customization-card"
      className="rounded-2xl border border-slate-800 bg-[#0b0e18] p-5 sm:p-6 space-y-4"
    >
      {/* Header & Global Toggle */}
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h3 className="text-base font-semibold text-white flex items-center gap-2">
            <Database className="w-4 h-4" style={{ color: palette.accent }} />
            Personal Yadu Customization
          </h3>
          <p className="text-xs text-slate-400 mt-0.5">
            Upload your personal Excel (.xlsx / .csv) or DOCX/PDF/TXT files so YADU answers questions about you offline with exact sources.
          </p>
        </div>

        <label className="inline-flex items-center gap-2 text-xs text-slate-200 cursor-pointer shrink-0">
          <input
            type="checkbox"
            data-testid="toggle-personal-knowledge"
            checked={personalKnowledgeEnabled}
            onChange={(e) => onToggleEnabled(e.target.checked)}
            className="accent-sky-400 w-4 h-4"
          />
          <span>Personal Knowledge {personalKnowledgeEnabled ? 'Enabled' : 'Disabled'}</span>
        </label>
      </div>

      {/* Privacy Notice */}
      <div className="rounded-xl border border-emerald-500/25 bg-emerald-500/5 px-3.5 py-2.5 text-xs text-emerald-200 flex items-start gap-2">
        <ShieldCheck className="w-4 h-4 text-emerald-400 shrink-0 mt-0.5" />
        <div>
          <strong>On-Device Privacy Notice:</strong> Uploaded files are parsed and stored locally on this device only. YADU never sends your personal documents or extracted facts to cloud AI APIs.
        </div>
      </div>

      {/* User Profile Scope Isolation */}
      <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-slate-800 bg-slate-900/50 px-3.5 py-2.5 text-xs">
        <div className="flex flex-wrap items-center gap-2">
          <span className="text-slate-400">Active Profile Scope:</span>
          <select
            aria-label="Active Knowledge Profile Scope"
            data-testid="profile-scope-select"
            value={activeProfileScopeId}
            onChange={(e) => switchProfileScope(e.target.value)}
            className="rounded-lg border border-slate-700 bg-slate-950 px-2.5 py-1 text-white text-xs"
          >
            {availableScopes.map((sc) => (
              <option key={sc} value={sc}>
                {sc}
              </option>
            ))}
          </select>
        </div>
        <div className="flex items-center gap-1.5">
          <input
            type="text"
            value={newScopeInput}
            onChange={(e) => setNewScopeInput(e.target.value)}
            placeholder="New profile id..."
            className="rounded-lg border border-slate-700 bg-slate-950 px-2.5 py-1 text-xs text-white w-32"
          />
          <button
            type="button"
            onClick={() => {
              const cleaned = newScopeInput.trim().toLowerCase().replace(/[^a-z0-9_-]+/g, '-');
              if (cleaned) {
                switchProfileScope(cleaned);
                setNewScopeInput('');
              }
            }}
            className="px-2.5 py-1 rounded-lg border border-slate-700 text-slate-200 hover:text-white"
          >
            Switch
          </button>
        </div>
      </div>

      {/* Step 1 & Step 2 Action Grid: Templates + Uploads */}
      <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
        <button
          type="button"
          data-testid="download-sample-excel-btn"
          onClick={() => {
            const bytes = generateSampleExcelBytes();
            triggerDownload(
              bytes,
              'Yadu_Personal_Profile_Template.xlsx',
              'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
            );
            setStatusNotice('Downloaded Yadu_Personal_Profile_Template.xlsx (8 sheets + Instructions).');
          }}
          className="inline-flex items-center justify-center gap-2 px-3.5 py-2.5 rounded-xl text-xs font-medium border border-slate-700 text-slate-100 hover:bg-slate-800/80 min-h-[42px]"
        >
          <Download className="w-4 h-4 text-emerald-400" />
          <span>Download Sample Excel</span>
        </button>

        <button
          type="button"
          data-testid="download-pdf-guide-btn"
          onClick={() => {
            const bytes = generatePdfInstructionsBytes();
            triggerDownload(bytes, 'Yadu_Personal_Data_Guide.pdf', 'application/pdf');
            setStatusNotice('Downloaded Yadu_Personal_Data_Guide.pdf (13-section setup & ChatGPT guide).');
          }}
          className="inline-flex items-center justify-center gap-2 px-3.5 py-2.5 rounded-xl text-xs font-medium border border-slate-700 text-slate-100 hover:bg-slate-800/80 min-h-[42px]"
        >
          <Download className="w-4 h-4 text-sky-400" />
          <span>Download PDF Instructions</span>
        </button>

        <button
          type="button"
          data-testid="upload-excel-btn"
          onClick={() => excelInputRef.current?.click()}
          className="inline-flex items-center justify-center gap-2 px-3.5 py-2.5 rounded-xl text-xs font-semibold text-slate-950 min-h-[42px]"
          style={{ backgroundColor: palette.accent }}
        >
          <FileSpreadsheet className="w-4 h-4" />
          <span>Upload Personal Excel (.xlsx / .csv)</span>
        </button>

        <button
          type="button"
          data-testid="upload-docx-btn"
          onClick={() => docInputRef.current?.click()}
          className="inline-flex items-center justify-center gap-2 px-3.5 py-2.5 rounded-xl text-xs font-semibold border border-slate-600 text-white hover:bg-slate-800 min-h-[42px]"
        >
          <FileText className="w-4 h-4 text-violet-400" />
          <span>Upload DOCX / TXT / PDF</span>
        </button>
      </div>

      {/* Hidden File Inputs */}
      <input
        ref={excelInputRef}
        data-testid="excel-file-input"
        type="file"
        accept=".xlsx,.csv"
        className="hidden"
        onChange={(e) => {
          void handleFileChosen(e.target.files?.[0]);
          e.target.value = '';
        }}
      />
      <input
        ref={docInputRef}
        data-testid="docx-file-input"
        type="file"
        accept=".docx,.txt,.pdf"
        className="hidden"
        onChange={(e) => {
          void handleFileChosen(e.target.files?.[0]);
          e.target.value = '';
        }}
      />
      <input
        ref={replaceInputRef}
        type="file"
        accept=".xlsx,.csv,.docx,.txt,.pdf"
        className="hidden"
        onChange={(e) => {
          const targetId = replacingDocId || undefined;
          void handleFileChosen(e.target.files?.[0], targetId);
          e.target.value = '';
        }}
      />

      {/* AI-Assisted ChatGPT Helper Prompt Drawer */}
      <div className="rounded-xl border border-slate-800 bg-slate-900/40 px-3.5 py-2.5 text-xs space-y-2">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <span className="text-slate-300">
            Need help filling your Excel? Upload the PDF Guide + Sample Excel to ChatGPT and paste the structured prompt.
          </span>
          <button
            type="button"
            onClick={() => setShowPromptBox((v) => !v)}
            className="text-sky-300 hover:text-sky-200 font-medium"
          >
            {showPromptBox ? 'Hide AI Prompt' : 'View AI Fill Prompt'}
          </button>
        </div>
        {showPromptBox && (
          <div className="space-y-2 pt-1">
            <pre className="rounded-lg bg-slate-950 border border-slate-800 p-2.5 text-[11px] text-slate-300 whitespace-pre-wrap">
              {CHATGPT_FILL_PROMPT}
            </pre>
            <button
              type="button"
              onClick={() => {
                navigator.clipboard?.writeText(CHATGPT_FILL_PROMPT).catch(() => {});
                setCopiedPrompt(true);
                window.setTimeout(() => setCopiedPrompt(false), 1800);
              }}
              className="px-3 py-1.5 rounded-lg border border-slate-700 text-slate-200 text-[11px]"
            >
              {copiedPrompt ? 'Copied!' : 'Copy ChatGPT Prompt'}
            </button>
          </div>
        )}
      </div>

      {/* Feedback Notices */}
      {uploadError && (
        <div
          data-testid="knowledge-upload-error"
          className="rounded-xl border border-rose-500/40 bg-rose-500/10 px-3.5 py-2.5 text-xs text-rose-200 flex items-center gap-2"
        >
          <AlertTriangle className="w-4 h-4 text-rose-400 shrink-0" />
          <span>{uploadError}</span>
        </div>
      )}
      {statusNotice && !uploadError && (
        <div
          data-testid="knowledge-status-notice"
          className="rounded-xl border border-sky-500/30 bg-sky-500/10 px-3.5 py-2 text-xs text-sky-200"
        >
          {statusNotice}
        </div>
      )}

      {/* Step 6: Preview Extracted Information (Approval Gate) */}
      {stagedPreview && (
        <div
          data-testid="knowledge-preview-panel"
          className="rounded-xl border border-amber-500/40 bg-[#070a12] p-4 space-y-3"
        >
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div>
              <h4 className="text-sm font-semibold text-amber-300">
                Preview Extracted Information · {stagedPreview.document.fileName}
              </h4>
              <p className="text-[11px] text-slate-400">
                {stagedPreview.records.length} extracted · {stagedPreview.duplicateCount} duplicates skipped ·{' '}
                {stagedPreview.skippedEmptyRows} empty/template rows skipped
              </p>
            </div>
            <div className="flex items-center gap-2 text-xs">
              <button
                type="button"
                data-testid="approve-knowledge-btn"
                onClick={handleApprovePreview}
                className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg bg-emerald-500/20 text-emerald-300 font-semibold"
              >
                <Check className="w-3.5 h-3.5" />
                Approve & Save ({selectedRecordIds.size})
              </button>
              <button
                type="button"
                onClick={() => {
                  setStagedPreview(null);
                  setSelectedRecordIds(new Set());
                }}
                className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg border border-slate-700 text-slate-300"
              >
                <X className="w-3.5 h-3.5" />
                Cancel
              </button>
            </div>
          </div>

          {stagedPreview.conflicts.length > 0 && (
            <div className="rounded-lg border border-amber-500/30 bg-amber-500/10 p-2.5 text-[11px] text-amber-200 space-y-1">
              <div className="font-semibold">
                {stagedPreview.conflicts.length} Conflict(s) Detected with Existing Documents:
              </div>
              {stagedPreview.conflicts.slice(0, 3).map((c) => (
                <div key={c.id}>
                  <strong>{c.factKey}:</strong> Existing ({c.existingSource}) vs New ({c.incomingSource})
                </div>
              ))}
            </div>
          )}

          <div className="max-h-[200px] overflow-y-auto space-y-1.5">
            {stagedPreview.records.map((rec) => {
              const checked = selectedRecordIds.has(rec.id);
              return (
                <label
                  key={rec.id}
                  className="flex items-start gap-2 rounded-lg border border-slate-800 px-3 py-2 text-xs cursor-pointer"
                >
                  <input
                    type="checkbox"
                    checked={checked}
                    onChange={(e) => {
                      const next = new Set(selectedRecordIds);
                      if (e.target.checked) next.add(rec.id);
                      else next.delete(rec.id);
                      setSelectedRecordIds(next);
                    }}
                    className="mt-0.5 accent-sky-400"
                  />
                  <div className="min-w-0 flex-1">
                    <div className="font-mono-tabular text-[11px] text-sky-300">
                      [{rec.normalizedCategory}] {rec.worksheetOrSection} · Row {rec.rowNumber}
                    </div>
                    <div className="text-slate-200 break-words">{rec.content}</div>
                  </div>
                </label>
              );
            })}
          </div>
        </div>
      )}

      {/* Step 3: My Knowledge Files Manager */}
      <div className="border-t border-slate-800 pt-3 space-y-2.5">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h4 className="text-xs font-semibold uppercase tracking-wider text-slate-300">
            My Knowledge Files ({scopedDocs.length})
          </h4>
          <div className="flex flex-wrap gap-2 text-xs">
            <button
              type="button"
              data-testid="rebuild-index-btn"
              onClick={() => {
                onRebuildIndex();
                setStatusNotice(`Rebuilt local search index across ${scopedRecords.length} knowledge records.`);
              }}
              className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg border border-slate-700 text-slate-200 hover:text-white"
            >
              <RefreshCw className="w-3.5 h-3.5" />
              Rebuild Index
            </button>
            {scopedDocs.length > 0 && (
              <button
                type="button"
                data-testid="clear-kb-btn"
                onClick={() => {
                  onClearKnowledgeBase();
                  setStatusNotice(`Cleared Personal Knowledge Base for profile "${activeProfileScopeId}".`);
                }}
                className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg border border-rose-500/40 text-rose-400"
              >
                <Trash2 className="w-3.5 h-3.5" />
                Clear Knowledge Base
              </button>
            )}
          </div>
        </div>

        {scopedDocs.length === 0 ? (
          <p className="text-xs text-slate-500 py-2">
            No uploaded files in profile &ldquo;{activeProfileScopeId}&rdquo; yet. Download the sample Excel or upload your own file above.
          </p>
        ) : (
          <div className="space-y-2" data-testid="knowledge-files-list">
            {scopedDocs.map((doc) => (
              <div
                key={doc.id}
                className="rounded-xl border border-slate-800 bg-slate-900/40 px-3.5 py-2.5 text-xs space-y-2"
              >
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="min-w-0">
                    <div className="font-medium text-white truncate">{doc.fileName}</div>
                    <div className="text-[11px] text-slate-400 font-mono-tabular">
                      {doc.fileType.toUpperCase()} · {formatBytes(doc.fileSizeBytes)} · {doc.recordCount} facts ·{' '}
                      {doc.status} · Index: {doc.indexStatus} · {new Date(doc.uploadedAt).toLocaleDateString()}
                    </div>
                  </div>
                  <div className="flex items-center gap-2 shrink-0">
                    <input
                      type="checkbox"
                      aria-label={`Toggle document ${doc.fileName}`}
                      checked={doc.enabled}
                      onChange={(e) => onToggleDocumentEnabled(doc.id, e.target.checked)}
                      className="accent-sky-400 w-3.5 h-3.5"
                    />
                    <button
                      type="button"
                      onClick={() => setInspectDocId((cur) => (cur === doc.id ? null : doc.id))}
                      className="px-2 py-1 rounded-lg border border-slate-700 text-slate-300 hover:text-white inline-flex items-center gap-1"
                    >
                      <Eye className="w-3 h-3" />
                      Preview
                    </button>
                    <button
                      type="button"
                      onClick={() => {
                        onReprocessDocument(doc.id);
                        setStatusNotice(`Re-indexed "${doc.fileName}".`);
                      }}
                      className="px-2 py-1 rounded-lg border border-slate-700 text-slate-300 hover:text-white"
                    >
                      Reprocess
                    </button>
                    <button
                      type="button"
                      onClick={() => {
                        setReplacingDocId(doc.id);
                        replaceInputRef.current?.click();
                      }}
                      className="px-2 py-1 rounded-lg border border-slate-700 text-slate-300 hover:text-white inline-flex items-center gap-1"
                    >
                      <Upload className="w-3 h-3" />
                      Replace
                    </button>
                    <button
                      type="button"
                      aria-label={`Delete ${doc.fileName}`}
                      onClick={() => onDeleteDocument(doc.id, true)}
                      className="text-slate-400 hover:text-rose-400 p-1"
                    >
                      <Trash2 className="w-3.5 h-3.5" />
                    </button>
                  </div>
                </div>
              </div>
            ))}
          </div>
        )}
      </div>

      {/* Step 7: Manage Extracted Records */}
      {scopedRecords.length > 0 && (
        <div className="border-t border-slate-800 pt-3 space-y-2">
          <div className="flex flex-wrap items-center justify-between gap-2 text-xs">
            <span className="text-slate-300 font-medium">
              Extracted Knowledge Records ({filteredRecords.length} of {scopedRecords.length})
              {inspectDocId ? ' · Filtered by document' : ''}
            </span>
            <div className="relative">
              <Search className="w-3.5 h-3.5 text-slate-400 absolute left-2.5 top-1/2 -translate-y-1/2" />
              <input
                type="text"
                value={kbSearch}
                onChange={(e) => setKbSearch(e.target.value)}
                placeholder="Search extracted facts..."
                className="rounded-lg border border-slate-800 bg-slate-900 pl-8 pr-3 py-1.5 text-xs text-white"
              />
            </div>
          </div>

          <div className="max-h-[180px] overflow-y-auto space-y-1.5">
            {filteredRecords.slice(0, 40).map((r) => (
              <div
                key={r.id}
                className="flex items-start justify-between gap-2 rounded-xl border border-slate-800 px-3 py-2 text-xs"
              >
                <div className="min-w-0">
                  <div className="font-mono-tabular text-[11px] text-sky-400">
                    [{r.normalizedCategory}] {r.documentName} · {r.worksheetOrSection} · Row {r.rowNumber}
                  </div>
                  <div className="text-slate-200 break-words">{r.content}</div>
                </div>
                <button
                  type="button"
                  aria-label={`Delete record ${r.id}`}
                  onClick={() => onDeleteRecord(r.id)}
                  className="text-slate-500 hover:text-rose-400 shrink-0"
                >
                  <Trash2 className="w-3.5 h-3.5" />
                </button>
              </div>
            ))}
          </div>
        </div>
      )}

      {/* Offline RAG Verification Console (No Home Screen Chat Box Added) */}
      <div className="border-t border-slate-800 pt-3 space-y-2">
        <div className="text-xs font-medium text-slate-300">
          Test Personal Knowledge Query (Local Offline RAG)
        </div>
        <form onSubmit={handleRunTestRag} className="flex gap-2 text-xs">
          <input
            type="text"
            data-testid="rag-test-input"
            value={testQuestion}
            onChange={(e) => setTestQuestion(e.target.value)}
            placeholder='e.g. "Yadu, meri education qualification kya hai?" or "Mere kitne projects hain?"'
            className="flex-1 rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-white"
          />
          <button
            type="submit"
            data-testid="rag-test-submit"
            className="px-4 py-2 rounded-xl font-semibold text-slate-950 shrink-0"
            style={{ backgroundColor: palette.accent }}
          >
            Ask YADU
          </button>
        </form>
        {testAnswer && (
          <div
            data-testid="rag-test-answer"
            className="rounded-xl border border-slate-800 bg-slate-950 p-3 text-xs space-y-1.5"
          >
            <div className="text-white leading-relaxed">{testAnswer.answerText}</div>
            {testAnswer.citations.length > 0 && (
              <div className="text-[11px] font-mono-tabular text-sky-400">
                Citations: {testAnswer.citations.map((c) => c.sourceLabel).join(' | ')}
              </div>
            )}
          </div>
        )}
      </div>
    </div>
  );
};
