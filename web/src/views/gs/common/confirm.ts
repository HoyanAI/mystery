/** 等待确认框：确认为真，取消或关闭为假（吞掉 rejection，避免控制台报错） */
export const ask = (confirmation: Promise<unknown> | undefined): Promise<boolean> => Promise.resolve(confirmation).then(() => true, () => false);
