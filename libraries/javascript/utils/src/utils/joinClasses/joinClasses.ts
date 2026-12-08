import uniqueClasses from '../uniqueClasses'

/**
 * Joins CSS class names into one `className`.
 * Empty values are left out and a class that appears more than once is kept once.
 * @param classNames space-separated strings of class names, or empty values
 * @returns the class names joined by spaces, or undefined when there are none
 */
export default function joinClasses(
  ...classNames: (string | null | undefined | false)[]
): string | undefined {
  const given = classNames.filter(
    (className): className is string => typeof className === 'string'
  )

  return uniqueClasses(given.join(' ')).join(' ') || undefined
}
