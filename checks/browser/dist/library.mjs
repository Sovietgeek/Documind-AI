// Sample policies belong to a fictional company. Each array entry is one page.
export const samples = [
  {
    id: 'people',
    name: 'Employee handbook',
    example: 'How many vacation days can I carry over?',
    pages: [
      'Annual leave and holidays. Full-time employees receive 24 days of paid annual leave each calendar year. Up to five unused vacation days can carry over to the next year and must be used by March 31. Request time off in the People portal at least five business days in advance.',
      'Hybrid working. Employees may work remotely up to three days per week. Teams meet at the office on Tuesdays and Thursdays. Requests for additional remote work days need written manager approval.',
      'Parental leave. New parents are eligible for 16 weeks of paid leave. Contact People Operations four weeks before your expected start date.',
    ],
  },
  {
    id: 'engineering',
    name: 'Engineering playbook',
    example: 'What is the code review process?',
    pages: [
      'Local setup. Install Java 21 and Docker Desktop. Clone the project repository, start the database with Docker Compose, then launch the Spring Boot service. Check the health endpoint before your first change.',
      'Code review process. Every pull request needs one approval from a teammate and a passing CI build. Changes to shared APIs also require approval from the service owner. Include test evidence in the pull request description.',
      'Release process. Production deployments run on weekdays before 3 PM. Deploy to staging first and run the smoke tests. The release owner monitors errors for 30 minutes after deployment.',
    ],
  },
  {
    id: 'expenses',
    name: 'Expense policy',
    example: 'When do I submit expense receipts?',
    pages: [
      'Expense reimbursement. Submit itemized receipts in the Finance portal within 30 days of purchase. Your manager reviews each expense before Finance schedules payment. Approved claims are paid on the next payroll date.',
      'Business travel. Book economy flights through the travel portal. The nightly hotel limit is $180. Get written approval before booking travel above the limit.',
    ],
  },
];

export async function parseFile(file) {
  if (file.size > 10 * 1024 * 1024) throw Error('Choose a file under 10 MB.');
  const bytes = await file.arrayBuffer();
  const digest = await crypto.subtle.digest('SHA-256', bytes);
  const id = Array.from(new Uint8Array(digest)).join('-');
  let pages;
  if (/\.pdf$/i.test(file.name)) {
    pages = await extractPdf(bytes);
  } else if (/\.txt$/i.test(file.name)) {
    pages = new TextDecoder().decode(bytes).match(/[\s\S]{1,3500}/gu) || [];
  } else throw Error('Choose a PDF or TXT file.');
  if (!pages.some((text) => text.trim()))
    throw Error('No selectable text found. Scanned PDFs need OCR.');
  if (pages.join('').length > 500000) throw Error('This document exceeds 500,000 characters.');
  return { id, name: file.name, pages };
}

async function extractPdf(data) {
  const pdf = await import('./pdf.min.mjs');
  pdf.GlobalWorkerOptions.workerSrc = new URL('./pdf.worker.min.mjs', import.meta.url).href;
  const task = pdf.getDocument({ data, useWorkerFetch: false, isEvalSupported: false });
  try {
    const document = await task.promise;
    if (document.numPages > 150) throw Error('Choose a PDF with up to 150 pages.');
    const pages = [];
    for (let number = 1; number <= document.numPages; number++) {
      const page = await document.getPage(number);
      const { items } = await page.getTextContent();
      pages.push(
        items
          .map((item) => item.str)
          .join(' ')
          .replace(/\s+/g, ' ')
          .trim(),
      );
      page.cleanup();
    }
    return pages;
  } finally {
    await task.destroy();
  }
}
