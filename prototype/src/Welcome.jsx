import React from "react";
import { ArrowRight, FileText } from "lucide-react";
import Landscape from "./Landscape";
export default function Welcome({ enter }) {
  return (
    <main>
      <div className="landing">
        <h1>
          When documents disagree,
          <br />
          see both sides.
        </h1>
        <p>
          Ask a question across your files, check the exact page and see when a
          new version changes an answer.
        </p>
        <button className="primary" onClick={enter}>
          Explore sample documents <ArrowRight />
        </button>
        <div className="scene">
          <Landscape />
          <div className="sampleCard">
            <div className="question">How much annual leave do I get?</div>
            <div className="author">
              <img src="/logo.svg" width="24" />
              DocuMind
            </div>
            <p>Two documents give different allowances.</p>
            <div className="row">
              <FileText />
              Leave Policy · p. 1 <strong>21 days</strong>
            </div>
            <div className="row">
              <FileText />
              Employee Handbook · p. 1 <strong>18 days</strong>
            </div>
          </div>
        </div>
      </div>
    </main>
  );
}
