import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from '../services/auth.service';

/**
 * Guard that only allows users with the 'USER' (Applicant) role.
 * CLAIMS_OFFICER, UNDERWRITER, and admin are redirected accordingly.
 */
export const applicantGuard: CanActivateFn = (route, state) => {
    const auth = inject(AuthService);
    const router = inject(Router);

    if (!auth.isLoggedIn()) {
        router.navigate(['/login']);
        return false;
    }

    if (auth.isApplicant()) {
        return true;
    }

    // Not an applicant → redirect based on their role
    const role = auth.getRole()?.toUpperCase();
    if (role === 'ADMIN') {
        router.navigate(['/admin']);
    } else if (role === 'CLAIMS_OFFICER') {
        router.navigate(['/claims-officer']);
    } else if (role === 'UNDERWRITER') {
        router.navigate(['/underwriter']);
    } else {
        router.navigate(['/']);
    }
    
    return false;
};
