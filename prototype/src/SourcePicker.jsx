import React, { useEffect, useRef } from "react";
import { X } from "lucide-react";

export default function SourcePicker({ documents, selected, compare, select, close }) {
  const dialog = useRef(null);
  useEffect(() => {
    const element = dialog.current;
    // The native dialog manages tab focus and returns it to the source button.
    element.showModal();
    return () => element.close();
  }, []);

  return (
    <dialog
      className="modal source-picker"
      aria-labelledby="source-picker-title"
      ref={dialog}
      onCancel={(event) => {
        event.preventDefault();
        close();
      }}
    >
      <div className="bar">
        <h2 id="source-picker-title">Sources</h2>
        <button type="button" title="Close" onClick={close}><X /></button>
      </div>
      <p>{compare ? "Choose two to six PDFs to compare." : "Choose up to six PDFs for this question."}</p>
      <div className="source-options">
        {documents.map(({ id, name }) => {
          const checked = selected.includes(id);
          return (
            <label key={id}>
              <input
                type="checkbox"
                checked={checked}
                disabled={!checked && selected.length >= 6}
                onChange={() => select(checked ? selected.filter((value) => value !== id) : [...selected, id])}
              />
              <span>{name}</span>
            </label>
          );
        })}
      </div>
      <button className="primary" disabled={compare && selected.length < 2} onClick={close}>
        Done
      </button>
    </dialog>
  );
}
