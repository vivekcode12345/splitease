import * as React from 'react';

type ButtonVariant = 'default' | 'emerald' | 'outline' | 'secondary' | 'destructive' | 'ghost';
type ButtonSize = 'default' | 'sm' | 'lg';

const variantClasses: Record<ButtonVariant, string> = {
    default: 'bg-slate-900 text-slate-50 hover:bg-slate-800',
    emerald: 'bg-emerald-600 text-white hover:bg-emerald-700',
    outline: 'border border-slate-200 bg-white hover:bg-slate-50',
    secondary: 'bg-slate-200 text-slate-900 hover:bg-slate-300',
    destructive: 'bg-rose-600 text-white hover:bg-rose-700',
    ghost: 'hover:bg-slate-200',
};

const sizeClasses: Record<ButtonSize, string> = {
    default: 'h-10 px-4 py-2',
    sm: 'h-9 rounded-md px-3',
    lg: 'h-11 rounded-md px-8',
};

interface ButtonProps extends React.ButtonHTMLAttributes<HTMLButtonElement> {
    variant?: ButtonVariant;
    size?: ButtonSize;
}

const Button = React.forwardRef<HTMLButtonElement, ButtonProps>(
    ({ className, variant = 'default', size = 'default', ...props }, ref) => {
        return (
            <button
                className={`inline-flex items-center justify-center rounded-md text-sm font-medium transition-colors focus:outline-none focus:ring-2 focus:ring-offset-2 disabled:opacity-50 disabled:pointer-events-none ${variantClasses[variant]} ${sizeClasses[size]} ${className || ''}`}
                ref={ref}
                {...props}
            />
        );
    }
);

Button.displayName = 'Button';

export { Button };